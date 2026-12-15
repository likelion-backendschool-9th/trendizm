package com.trendizm.backend.feed.support;

import com.trendizm.backend.feed.application.port.out.external.CachedFeedClick;
import com.trendizm.backend.feed.application.port.out.external.FeedClickCache;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 클릭 모음. 테스트 환경에는 Redis가 없어서 메모리에 둔다. RedisFeedClickCache와 같은 규칙으로 동작한다
 * (2초 규칙은 넘겨받은 시각으로 판단한다). src/test에 있는 @Component라 모든 @SpringBootTest에서 대신 쓰인다(@Primary).
 * 스케줄러도 테스트 중에 돌 수 있어서, 테스트는 회원 id를 다른 테스트와 겹치지 않게 쓰거나 clear()로 비운다.
 */
@Primary
@Component
public class InMemoryFeedClickCache implements FeedClickCache {

    private final Map<Long, Instant> active = new HashMap<>();
    private final Map<Long, Map<Long, CachedFeedClick>> clicks = new HashMap<>();
    private final Map<List<Long>, Instant> debounceUntil = new HashMap<>();

    @Override
    public synchronized boolean record(Long userId, Long feedId, Instant clickedAt, Duration debounce,
            int maxFeeds) {
        Instant until = debounceUntil.get(List.of(userId, feedId));
        if (until != null && clickedAt.isBefore(until)) {
            return false;
        }
        debounceUntil.put(List.of(userId, feedId), clickedAt.plus(debounce));
        Map<Long, CachedFeedClick> userClicks = clicks.computeIfAbsent(userId, id -> new LinkedHashMap<>());
        CachedFeedClick previous = userClicks.get(feedId);
        userClicks.put(feedId, new CachedFeedClick(feedId, previous == null ? 1 : previous.count() + 1, clickedAt));
        while (userClicks.size() > maxFeeds) {
            userClicks.values().stream()
                    .min(Comparator.comparing(CachedFeedClick::lastClickedAt))
                    .ifPresent(oldest -> userClicks.remove(oldest.feedId()));
        }
        active.put(userId, clickedAt);
        return true;
    }

    @Override
    public synchronized List<Long> findIdleUserIds(Instant idleBefore, int limit) {
        return active.entrySet().stream()
                .filter(entry -> !entry.getValue().isAfter(idleBefore))
                .sorted(Map.Entry.comparingByValue())
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    @Override
    public synchronized List<CachedFeedClick> take(Long userId, Instant idleBefore) {
        Instant last = active.get(userId);
        if (idleBefore != null && last != null && last.isAfter(idleBefore)) {
            return List.of();
        }
        active.remove(userId);
        Map<Long, CachedFeedClick> taken = clicks.remove(userId);
        if (taken == null) {
            return List.of();
        }
        List<CachedFeedClick> result = new ArrayList<>(taken.values());
        result.sort(Comparator.comparing(CachedFeedClick::lastClickedAt));
        return result;
    }

    @Override
    public synchronized void restore(Long userId, List<CachedFeedClick> restored) {
        if (restored.isEmpty()) {
            return;
        }
        Map<Long, CachedFeedClick> userClicks = clicks.computeIfAbsent(userId, id -> new LinkedHashMap<>());
        Instant latest = active.get(userId);
        for (CachedFeedClick click : restored) {
            CachedFeedClick current = userClicks.get(click.feedId());
            userClicks.put(click.feedId(), current == null ? click
                    : new CachedFeedClick(click.feedId(), current.count() + click.count(),
                            later(current.lastClickedAt(), click.lastClickedAt())));
            latest = latest == null ? click.lastClickedAt() : later(latest, click.lastClickedAt());
        }
        active.put(userId, latest);
    }

    /** 테스트가 확인용으로 본다. 그 회원이 모아 둔 클릭(꺼내지 않는다) */
    public synchronized List<CachedFeedClick> peek(Long userId) {
        return List.copyOf(clicks.getOrDefault(userId, Map.of()).values());
    }

    public synchronized void clear() {
        active.clear();
        clicks.clear();
        debounceUntil.clear();
    }

    private static Instant later(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }
}
