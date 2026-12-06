package com.trendizm.backend.activity.application.port.in;

import com.trendizm.backend.activity.application.dto.PopularSearch;
import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.activity.application.port.out.ActivityDedupStore;
import com.trendizm.backend.activity.application.port.out.SearchCounter;
import com.trendizm.backend.activity.application.port.out.UserActivityLogRepository;
import com.trendizm.backend.activity.domain.entity.UserActivityLog;
import com.trendizm.backend.activity.domain.enums.ActivityAction;
import com.trendizm.backend.activity.domain.enums.ActivityTargetType;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import com.trendizm.backend.lookup.application.dto.MemeSearchedEvent;
import com.trendizm.backend.lookup.application.dto.MemeViewedEvent;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.member.application.dto.MemberAnonymizedEvent;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 활동 기록과 인기 검색어(#194).
 * - 이벤트는 검색·조회가 끝난 뒤(커밋 뒤, 트랜잭션이 없으면 바로) 다른 스레드(@Async, 기본 실행기)에서 처리한다. 검색·조회 응답은 느려지지 않고,
 *   기록에 실패해도 검색에는 영향이 없다(로그만 남긴다).
 * - 검색·보기 리스너에는 트랜잭션을 걸지 않는다. 비로그인 검색은 Redis만 쓰는데 트랜잭션을 걸면 DB 연결을 괜히 잡는다.
 *   기록 저장(save)은 그 자체로 트랜잭션이 있다. 익명화 때 지우기(일괄 삭제)만 리스너에 새 트랜잭션을 건다
 *   (같은 클래스의 @Transactional 메서드를 불러서는 트랜잭션이 적용되지 않기 때문)
 * - 인기 검색어는 시간(한국 시간) 단위로 센 고유 방문자 수를 최근 24시간치 합쳐 고른다. 같은 방문자는 여러 시간에 검색해도 한 명이다
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActivityServiceImpl implements ActivityService {

    /** 같은 기록을 다시 남기지 않는 시간 */
    static final Duration DEDUP_WINDOW = Duration.ofMinutes(10);
    /** 활동 기록 보관 기간 */
    static final Duration RETENTION = Duration.ofDays(90);
    /** 인기 검색어 개수와 순위에 오르는 최소 고유 방문자 수 */
    static final int POPULAR_SIZE = 5;
    static final long MIN_VISITORS = 3;
    /** 고유 방문자를 정확히 셀 후보 수. 시간마다 센 수의 합으로 먼저 고른다 */
    static final int CANDIDATES = 50;
    /** 인기 검색어 결과를 다시 쓰는 시간 */
    static final Duration POPULAR_CACHE = Duration.ofMinutes(5);
    /** 최근 본 밈을 찾으려고 읽는 기록 수. 같은 문서를 여러 번 봤어도 size개를 채울 만큼 넉넉히 읽는다 */
    static final int RECENT_SCAN = 100;

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");
    /** 익명 방문자 id(Next가 만드는 UUID). 형식이 다르면 세지 않는다 */
    private static final Pattern VISITOR_ID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final UserActivityLogRepository logRepository;
    private final SearchCounter searchCounter;
    private final ActivityDedupStore dedupStore;
    private final MemeService memeService;
    private final Clock clock;

    /** 인기 검색어 결과와 만든 시각. 서버 한 대라 메모리에 둔다 */
    private volatile CachedPopular cachedPopular;

    private record CachedPopular(List<PopularSearch> result, Instant until) {
    }

    // ── 이벤트 ──

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onSearched(MemeSearchedEvent event) {
        try {
            search(event.word(), event.viewerId(), event.visitorId());
        } catch (RuntimeException e) {
            log.warn("검색 기록 실패 keyword={}", event.word(), e);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onMemeViewed(MemeViewedEvent event) {
        try {
            view(event.memeId(), event.viewerId());
        } catch (RuntimeException e) {
            log.warn("문서 보기 기록 실패 memeId={}", event.memeId(), e);
        }
    }

    /** 익명화가 커밋된 뒤 그 회원의 기록을 지운다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onAnonymized(MemberAnonymizedEvent event) {
        logRepository.deleteAllOfUser(event.memberId());
    }

    // ── in 포트 ──

    @Override
    @Transactional
    public void recordSearch(String keyword, Long userId, String visitorId) {
        search(keyword, userId, visitorId);
    }

    @Override
    @Transactional
    public void recordMemeView(Long memeId, Long userId) {
        view(memeId, userId);
    }

    @Override
    public List<PopularSearch> getPopularSearches() {
        Instant now = clock.instant();
        CachedPopular cached = cachedPopular;
        if (cached != null && now.isBefore(cached.until())) {
            return cached.result();
        }
        ZonedDateTime hour = now.atZone(ZONE);
        List<String> current = hours(hour, 0);
        List<String> previous = hours(hour, 24);
        List<String> ranking = rank(current);
        Map<String, Integer> previousRanks = new HashMap<>();
        List<String> before = rank(previous);
        for (int i = 0; i < before.size(); i++) {
            previousRanks.put(before.get(i), i + 1);
        }
        List<PopularSearch> result = IntStream.range(0, Math.min(POPULAR_SIZE, ranking.size()))
                .mapToObj(i -> {
                    String keyword = ranking.get(i);
                    Integer previousRank = previousRanks.get(keyword);
                    return previousRank == null
                            ? new PopularSearch(i + 1, keyword, 0, true)
                            : new PopularSearch(i + 1, keyword, previousRank - (i + 1), false);
                })
                .toList();
        cachedPopular = new CachedPopular(result, now.plus(POPULAR_CACHE));
        return result;
    }

    @Override
    public List<MemeCardResponse> getRecentMemes(Long userId, int size) {
        Set<Long> ids = new LinkedHashSet<>();
        logRepository.findByUserIdAndActionAndTargetTypeOrderByCreatedAtDescIdDesc(
                        userId, ActivityAction.VIEW, ActivityTargetType.MEME, PageRequest.of(0, RECENT_SCAN))
                .forEach(entry -> ids.add(entry.getTargetId()));
        // 숨기거나 지운 문서가 빠지므로 다 받은 뒤 size개로 자른다
        return memeService.getVisibleMemes(List.copyOf(ids)).stream().limit(size).toList();
    }

    @Override
    @Transactional
    public void deleteRecordsOf(Long userId) {
        logRepository.deleteAllOfUser(userId);
    }

    @Override
    @Transactional
    public int deleteExpiredRecords() {
        return logRepository.deleteCreatedBefore(now().minus(RETENTION));
    }

    // ── 내부 ──

    /** 인기 검색어에 세고(방문자가 있을 때), 로그인 회원이면 활동 기록도 남긴다 */
    private void search(String keyword, Long userId, String visitorId) {
        if (keyword == null || keyword.isBlank()) {
            return;
        }
        String visitor = userId != null ? "m:" + userId
                : visitorId != null && VISITOR_ID.matcher(visitorId).matches() ? "v:" + visitorId.toLowerCase() : null;
        if (visitor != null) {
            searchCounter.add(clock.instant().atZone(ZONE).format(HOUR), keyword, visitor);
        }
        // 정규화하며 길어진 드문 검색어는 칼럼에 들어가지 않아 기록하지 않는다(집계에는 센다)
        if (userId != null && keyword.length() <= UserActivityLog.MAX_KEYWORD_LENGTH
                && dedupStore.firstWithin("activity:dedup:search:" + userId + ":" + keyword, DEDUP_WINDOW)) {
            logRepository.save(UserActivityLog.search(userId, ActivityTargetType.MEME, keyword));
        }
    }

    private void view(Long memeId, Long userId) {
        if (userId == null || memeId == null) {
            return;
        }
        if (dedupStore.firstWithin("activity:dedup:view:" + userId + ":MEME:" + memeId, DEDUP_WINDOW)) {
            logRepository.save(UserActivityLog.view(userId, ActivityTargetType.MEME, memeId));
        }
    }

    /** hour부터 거꾸로 skip시간을 건너뛴 24시간의 키. 예: skip 0 = 지금 시간을 포함한 최근 24시간 */
    private static List<String> hours(ZonedDateTime hour, int skip) {
        return IntStream.range(skip, skip + 24).mapToObj(i -> hour.minusHours(i).format(HOUR)).toList();
    }

    /** 그 시간들의 순위(검색어). 방문자 MIN_VISITORS명 이상이고 공개 문서가 있는 검색어만, 방문자 많은 순(같으면 가나다순) */
    private List<String> rank(List<String> hours) {
        List<String> candidates = searchCounter.candidates(hours, CANDIDATES);
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<String, Long> visitors = searchCounter.countVisitors(hours, candidates);
        List<String> enough = candidates.stream().filter(keyword -> visitors.getOrDefault(keyword, 0L) >= MIN_VISITORS).toList();
        if (enough.isEmpty()) {
            return List.of();
        }
        Set<String> withMemes = memeService.findWordsWithVisibleMemes(enough);
        return enough.stream()
                .filter(withMemes::contains)
                .sorted(Comparator.comparing((String keyword) -> visitors.get(keyword)).reversed()
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    /** created_at(LocalDateTime.now)과 같은 시간대로 비교한다 */
    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
    }
}
