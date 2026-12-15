package com.trendizm.backend.activity.application.port.in;

import com.trendizm.backend.activity.application.dto.ActivityPopularSearchesResponse;
import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.activity.application.port.out.external.ActivityDedupStore;
import com.trendizm.backend.activity.application.port.out.external.SearchCounter;
import com.trendizm.backend.activity.application.port.out.UserActivityLogRepository;
import com.trendizm.backend.activity.domain.entity.UserActivityLog;
import com.trendizm.backend.activity.domain.enums.ActivityAction;
import com.trendizm.backend.activity.domain.enums.ActivityTargetType;
import com.trendizm.backend.lookup.application.dto.ActivityMeRecentMemesResponse;
import com.trendizm.backend.lookup.application.event.MemeSearchedEvent;
import com.trendizm.backend.lookup.application.event.MemeViewedEvent;
import com.trendizm.backend.global.web.ClientIp;
import com.trendizm.backend.lookup.application.port.MemeService;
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
import java.util.concurrent.locks.ReentrantLock;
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
 * - 검색·보기 리스너에는 트랜잭션을 걸지 않는다. 검색은 Redis만 쓰는데 트랜잭션을 걸면 DB 연결을 괜히 잡는다.
 *   기록 저장(save)은 그 자체로 트랜잭션이 있다. 익명화 때 지우기는 adapter/in/event의 리스너가 익명화와 같은 트랜잭션에서 부른다
 * - 인기 검색어는 시간(한국 시간) 단위로 센 고유 방문자 수를 최근 24시간치 합쳐 고른다. 같은 방문자는 여러 시간에 검색해도 한 명이다.
 *   방문자는 로그인 회원이면 회원 id, 비로그인이면 사용자 IP(IPv6는 /64)다. IP는 Redis HyperLogLog에 해시로만 남아 꺼낼 수 없다
 * - 검색어는 활동 기록에 남기지 않는다. 쓰는 기능이 아직 없어서다(생기면 그때 SEARCH로 남긴다)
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
    /** 집계를 읽지 못했을 때 다시 읽어 볼 때까지의 시간. 그동안은 직전 결과(없으면 빈 목록)를 준다 */
    static final Duration POPULAR_RETRY = Duration.ofSeconds(30);
    /** 최근 본 밈을 찾으려고 읽는 기록 수. 같은 문서를 여러 번 봤어도 size개를 채울 만큼 넉넉히 읽는다 */
    static final int RECENT_SCAN = 100;

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final UserActivityLogRepository logRepository;
    private final SearchCounter searchCounter;
    private final ActivityDedupStore dedupStore;
    private final MemeService memeService;
    private final Clock clock;

    /** 인기 검색어 결과와 다시 쓸 수 있는 시각. 서버 한 대라 메모리에 둔다 */
    private volatile CachedPopular cachedPopular;
    /** 인기 검색어를 다시 계산하는 요청을 하나로 묶는다 */
    private final ReentrantLock refreshLock = new ReentrantLock();

    private record CachedPopular(List<ActivityPopularSearchesResponse> result, Instant until) {
    }

    // ── 이벤트 ──

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onSearched(MemeSearchedEvent event) {
        try {
            search(event.word(), event.viewerId(), event.clientIp());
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

    // ── in 포트 ──

    /** Redis만 쓰므로 DB 연결을 잡지 않는다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recordSearch(String keyword, Long userId, String clientIp) {
        search(keyword, userId, clientIp);
    }

    @Override
    @Transactional
    public void recordMemeView(Long memeId, Long userId) {
        view(memeId, userId);
    }

    /**
     * 트랜잭션을 걸지 않는다(NOT_SUPPORTED). 캐시를 돌려줄 때도, Redis를 여러 번 읽는 동안에도 DB 연결을 쥐지 않는다.
     * 공개 문서가 있는 단어 확인은 lookup in 포트가 자기 짧은 트랜잭션으로 한다.
     * 다시 계산은 한 요청만 한다(tryLock). 그동안 다른 요청은 기다리지 않고 직전 결과(없으면 빈 목록)를 받는다
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<ActivityPopularSearchesResponse> getPopularSearches() {
        CachedPopular cached = cachedPopular;
        if (cached != null && clock.instant().isBefore(cached.until())) {
            return cached.result();
        }
        if (!refreshLock.tryLock()) {
            return cached == null ? List.of() : cached.result();
        }
        try {
            // 락을 기다리는 사이 다른 요청이 이미 다시 계산했으면 그 결과를 쓴다
            cached = cachedPopular;
            Instant now = clock.instant();
            if (cached != null && now.isBefore(cached.until())) {
                return cached.result();
            }
            List<ActivityPopularSearchesResponse> result;
            try {
                result = popularSearches(now);
            } catch (RuntimeException e) {
                // Redis·DB를 읽지 못했다. 빈 결과를 5분 동안 보이지 않게, 직전 결과를 잠깐 다시 쓰고 곧 다시 읽어 본다
                log.warn("인기 검색어 집계 조회 실패: {}", e.getMessage());
                List<ActivityPopularSearchesResponse> previous = cached == null ? List.of() : cached.result();
                cachedPopular = new CachedPopular(previous, now.plus(POPULAR_RETRY));
                return previous;
            }
            cachedPopular = new CachedPopular(result, now.plus(POPULAR_CACHE));
            return result;
        } finally {
            refreshLock.unlock();
        }
    }

    private List<ActivityPopularSearchesResponse> popularSearches(Instant now) {
        ZonedDateTime hour = now.atZone(ZONE);
        List<String> current = hours(hour, 0);
        List<String> previous = hours(hour, 24);
        List<String> ranking = rank(current);
        Map<String, Integer> previousRanks = new HashMap<>();
        List<String> before = rank(previous);
        for (int i = 0; i < before.size(); i++) {
            previousRanks.put(before.get(i), i + 1);
        }
        return IntStream.range(0, Math.min(POPULAR_SIZE, ranking.size()))
                .mapToObj(i -> {
                    String keyword = ranking.get(i);
                    Integer previousRank = previousRanks.get(keyword);
                    return previousRank == null
                            ? new ActivityPopularSearchesResponse(i + 1, keyword, 0, true)
                            : new ActivityPopularSearchesResponse(i + 1, keyword, previousRank - (i + 1), false);
                })
                .toList();
    }

    @Override
    public List<ActivityMeRecentMemesResponse> getRecentMemes(Long userId, int size) {
        Set<Long> ids = new LinkedHashSet<>();
        logRepository.findByUserIdAndActionAndTargetTypeOrderByCreatedAtDescIdDesc(
                        userId, ActivityAction.VIEW, ActivityTargetType.MEME, PageRequest.of(0, RECENT_SCAN))
                .forEach(entry -> ids.add(entry.getTargetId()));
        // 숨기거나 지운 문서가 빠지므로 다 받은 뒤 size개로 자른다
        return memeService.getVisibleMemes(List.copyOf(ids)).stream()
                .limit(size)
                .map(ActivityMeRecentMemesResponse::of)
                .toList();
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

    /** 인기 검색어에 센다. 방문자는 로그인 회원 id, 없으면 사용자 IP. IP도 없거나 IP가 아니면(로컬 실행 등) 세지 않는다 */
    private void search(String keyword, Long userId, String clientIp) {
        if (keyword == null || keyword.isBlank()) {
            return;
        }
        String ip = ClientIp.normalize(clientIp);
        String visitor = userId != null ? "m:" + userId : ip != null ? "ip:" + ip : null;
        if (visitor != null) {
            searchCounter.add(clock.instant().atZone(ZONE).format(HOUR), keyword, visitor);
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

    /** 그 시간들의 순위(검색어). 방문자 MIN_VISITORS명 이상이고 공개 문서가 있는 검색어만(경고 단어는 뺀다), 방문자 많은 순(같으면 가나다순) */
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
        Set<String> withMemes = memeService.findWordsWithPublicMemes(enough);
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
