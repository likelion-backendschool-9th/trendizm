package com.trendizm.backend.feed.application.port.out.external;

import java.time.Instant;

/** Redis에 모아 둔, 아직 DB(feed_clicks)에 반영하지 않은 클릭. 회원의 피드 하나마다 하나다 */
public record CachedFeedClick(Long feedId, int count, Instant lastClickedAt) {
}
