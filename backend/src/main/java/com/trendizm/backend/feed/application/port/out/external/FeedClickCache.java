package com.trendizm.backend.feed.application.port.out.external;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 반영하기 전의 클릭을 모아 둔다. 구현체는 adapter/out/redis/RedisFeedClickCache, 테스트는 메모리 구현(InMemoryFeedClickCache).
 * 회원마다 피드별 누른 횟수와 마지막으로 누른 시각, 그리고 회원의 마지막 클릭 시각(떠났는지 판단)을 둔다.
 * 저장소가 응답하지 않으면 예외를 던지지 않는다. 클릭은 버리고(record false), 조회는 빈 목록이다.
 */
public interface FeedClickCache {

    /**
     * 클릭 하나를 모은다. 확인과 기록을 한 번에 한다.
     * - 같은 피드를 debounce 안에 다시 누른 것이면 세지 않고 false
     * - 회원마다 최근에 누른 피드 maxFeeds개까지만 두고, 넘으면 가장 오래전에 누른 피드를 지운다
     */
    boolean record(Long userId, Long feedId, Instant clickedAt, Duration debounce, int maxFeeds);

    /** 마지막 클릭이 idleBefore와 같거나 그 전인 회원. 오래된 순으로 limit명까지 */
    List<Long> findIdleUserIds(Instant idleBefore, int limit);

    /**
     * 그 회원이 모은 클릭을 꺼내고 지운다(한 번에 해서 두 곳에서 동시에 꺼내도 한쪽만 받는다). 없으면 빈 목록.
     * idleBefore가 null이 아니면, 그 뒤에 누른 회원(그사이 다시 누름)은 꺼내지 않고 빈 목록이다
     */
    List<CachedFeedClick> take(Long userId, Instant idleBefore);

    /** 꺼냈지만 DB에 반영하지 못한 클릭을 되돌린다. 다음 확인 때 다시 반영한다 */
    void restore(Long userId, List<CachedFeedClick> clicks);
}
