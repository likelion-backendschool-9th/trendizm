package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.out.FeedClickRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.application.port.out.external.CachedFeedClick;
import com.trendizm.backend.feed.application.port.out.external.FeedClickCache;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedClick;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 피드 클릭 모으기와 반영(FeedClickService 주석).
 * 반영은 회원마다 짧은 트랜잭션 하나다(transactionTemplate). 그래서 클릭을 받고 반영하는 메서드는 트랜잭션을 열지 않는다(NOT_SUPPORTED).
 * 열면 클릭 하나를 받을 때도 DB 연결을 잡고, 반영 트랜잭션이 바깥 읽기 전용 트랜잭션에 묶여 저장되지 않는다.
 * 같은 회원의 반영이 동시에 돌 수 있다(1분 확인과 페이지 진입). Redis에서 꺼내는 일은 한쪽만 받지만, 앞의 반영이 끝나기 전에
 * 다음 클릭을 꺼내 반영할 수는 있어서, 새 줄은 insertIfAbsent로 넣고 있는 줄은 잠가서 더한다.
 * 줄을 잠그고 넣는 순서는 id 순(feed_clicks는 피드 id, user_clusters는 클러스터 id)으로 일정하게 해서, 두 반영이 서로 상대가
 * 잡은 줄을 기다리지 않게 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedClickServiceImpl implements FeedClickService {

    /** 같은 피드를 이 시간 안에 다시 누르면 세지 않는다 */
    static final Duration DEBOUNCE = Duration.ofSeconds(2);

    /** 이 시간 동안 누르지 않으면 페이지를 떠난 것으로 보고 반영한다 */
    static final Duration IDLE = Duration.ofMinutes(5);

    /** user_clusters를 계산할 때 보는 최근에 누른 피드 수. Redis에도 회원마다 이만큼만 모은다 */
    static final int RECENT_CLICK_LIMIT = 200;

    /** 1분 확인 한 번에 반영하는 최대 회원 수. 남은 회원은 다음 확인 때 반영한다 */
    static final int FLUSH_BATCH = 500;

    /** 클릭 기록(feed_clicks) 보관 기간. 마지막으로 누른 시각부터 센다 */
    static final Duration RETENTION = Duration.ofDays(90);

    /** 반영한 피드가 이 상태일 때만 센다. 숨긴 피드(HIDDEN)와 없는 피드의 클릭은 버린다 */
    private static final FeedStatus COUNTED = FeedStatus.PUBLIC;

    private final FeedClickCache clickCache;
    private final FeedClickRepository feedClickRepository;
    private final FeedRepository feedRepository;
    private final FeedClusterRepository feedClusterRepository;
    private final UserClusterRepository userClusterRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recordClick(Long userId, Long feedId) {
        clickCache.record(userId, feedId, clock.instant(), DEBOUNCE, RECENT_CLICK_LIMIT);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void flushClicks(Long userId) {
        flush(userId, clickCache.take(userId, null));
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int flushIdleClicks() {
        Instant idleBefore = clock.instant().minus(IDLE);
        int flushed = 0;
        for (Long userId : clickCache.findIdleUserIds(idleBefore, FLUSH_BATCH)) {
            // 찾은 뒤 그사이 다시 누른 회원은 꺼내지 않는다(아직 페이지에 있다)
            if (flush(userId, clickCache.take(userId, idleBefore))) {
                flushed++;
            }
        }
        return flushed;
    }

    /**
     * 익명화 트랜잭션에 참여한다(@Transactional). Redis의 클릭은 꺼내 버린다. 익명화가 취소돼도 되돌리지 않지만,
     * 지울 회원의 반영 전 클릭이라 잃어도 된다
     */
    @Override
    @Transactional
    public void deleteRecordsOf(Long userId) {
        clickCache.take(userId, null);
        feedClickRepository.deleteAllOfUser(userId);
        userClusterRepository.deleteAllOfUser(userId);
    }

    @Override
    @Transactional
    public int deleteExpiredClicks() {
        LocalDateTime before = LocalDateTime.ofInstant(clock.instant().minus(RETENTION), ZoneId.systemDefault());
        return feedClickRepository.deleteLastClickedBefore(before);
    }

    /** 꺼낸 클릭을 반영한다. 반영하지 못하면 Redis에 되돌린다. 반영했으면 true */
    private boolean flush(Long userId, List<CachedFeedClick> clicks) {
        if (clicks.isEmpty()) {
            return false;
        }
        try {
            transactionTemplate.executeWithoutResult(status -> apply(userId, clicks));
            return true;
        } catch (RuntimeException e) {
            log.warn("피드 클릭을 반영하지 못해 Redis에 되돌립니다. userId={}, 피드 {}건", userId, clicks.size(), e);
            clickCache.restore(userId, clicks);
            return false;
        }
    }

    /** feed_clicks에 더하고 user_clusters를 다시 계산한다. 셀 피드가 하나도 없으면 아무것도 바꾸지 않는다 */
    private void apply(Long userId, List<CachedFeedClick> clicks) {
        Set<Long> counted = feedRepository.findByIdInAndStatus(
                        clicks.stream().map(CachedFeedClick::feedId).toList(), COUNTED).stream()
                .map(Feed::getId)
                .collect(Collectors.toSet());
        List<CachedFeedClick> valid = clicks.stream()
                .filter(click -> counted.contains(click.feedId()))
                .sorted(Comparator.comparing(CachedFeedClick::feedId))
                .toList();
        if (valid.isEmpty()) {
            return;
        }
        Map<Long, FeedClick> existing = feedClickRepository.findByUserIdAndFeedIdInForUpdate(userId, counted).stream()
                .collect(Collectors.toMap(FeedClick::getFeedId, Function.identity()));
        Instant now = clock.instant();
        for (CachedFeedClick click : valid) {
            LocalDateTime clickedAt = LocalDateTime.ofInstant(click.lastClickedAt(), ZoneId.systemDefault());
            FeedClick row = existing.get(click.feedId());
            if (row == null) {
                FeedClick created = FeedClick.create(userId, click.feedId(), click.count(), clickedAt, now);
                if (feedClickRepository.insertIfAbsent(created.getId(), userId, click.feedId(), clickedAt,
                        click.count()) == 1) {
                    continue;
                }
                // 그사이 다른 반영이 같은 줄을 넣었다
                row = feedClickRepository.findByUserIdAndFeedIdInForUpdate(userId, List.of(click.feedId())).stream()
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("feed_clicks 줄을 찾지 못했습니다. feedId="
                                + click.feedId()));
            }
            row.addClicks(click.count(), clickedAt);
        }
        recalculate(userId);
    }

    /**
     * user_clusters를 다시 계산한다.
     * 최근에 누른 피드 RECENT_CLICK_LIMIT개에서 클러스터마다 (피드 연관도 × 누른 횟수)를 더해 점수로 삼고, 점수 높은 순
     * (같으면 더 최근에 누른 피드의 클러스터, 같으면 클러스터 id 순)으로 UserCluster.MAX_PER_USER개를 남긴다.
     * 연관도는 가장 높은 점수를 100으로 맞춘 값이다(반올림, 최소 1). 바뀐 연관도만 고치고, 새 클러스터는 넣고, 빠진 클러스터는 지운다
     */
    private void recalculate(Long userId) {
        List<FeedClick> recent = feedClickRepository.findByUserIdOrderByLastClickedAtDesc(userId,
                PageRequest.of(0, RECENT_CLICK_LIMIT));
        Map<Long, Integer> recency = new HashMap<>();
        Map<Long, Integer> clickCounts = new HashMap<>();
        for (int i = 0; i < recent.size(); i++) {
            recency.put(recent.get(i).getFeedId(), i);
            clickCounts.put(recent.get(i).getFeedId(), recent.get(i).getClickCount());
        }
        Map<Long, Long> scores = new HashMap<>();
        Map<Long, Integer> latest = new HashMap<>();
        if (!recent.isEmpty()) {
            for (FeedCluster link : feedClusterRepository.findByFeedIdIn(recency.keySet())) {
                scores.merge(link.getClusterId(), (long) link.getRelevance() * clickCounts.get(link.getFeedId()),
                        Long::sum);
                latest.merge(link.getClusterId(), recency.get(link.getFeedId()), Math::min);
            }
        }
        List<Long> ranked = scores.keySet().stream()
                .sorted(Comparator.<Long>comparingLong(scores::get).reversed()
                        .thenComparing(latest::get)
                        .thenComparing(Comparator.naturalOrder()))
                .limit(UserCluster.MAX_PER_USER)
                .toList();
        Map<Long, Integer> target = new TreeMap<>(); // 클러스터 id 순으로 넣는다(클래스 주석)
        if (!ranked.isEmpty()) {
            double top = scores.get(ranked.getFirst());
            ranked.forEach(clusterId -> target.put(clusterId, relevance(scores.get(clusterId), top)));
        }

        List<Long> removed = new ArrayList<>();
        for (UserCluster current : userClusterRepository.findByUserId(userId)) {
            Integer relevance = target.remove(current.getClusterId());
            if (relevance == null) {
                removed.add(current.getClusterId());
            } else if (relevance != current.getRelevance().intValue()) {
                current.changeRelevance(relevance);
            }
        }
        if (!removed.isEmpty()) {
            userClusterRepository.deleteByUserIdAndClusterIdIn(userId, removed);
        }
        target.forEach((clusterId, relevance) -> userClusterRepository.insertIfAbsent(userId, clusterId, relevance));
    }

    private static int relevance(long score, double top) {
        long scaled = Math.round(score * (double) FeedCluster.RELEVANCE_MAX / top);
        return Math.clamp(scaled, FeedCluster.RELEVANCE_MIN, FeedCluster.RELEVANCE_MAX);
    }
}
