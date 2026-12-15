package com.trendizm.backend.feed.application.port.out.external;

import java.time.LocalDateTime;

/**
 * 개인화 목록의 피드 하나와 정렬 값(FeedRepository.findPersonalFeedScores).
 * - score: 피드에 이은 클러스터 중 열린 회원 클러스터와 맞는 것마다 (회원 연관도 × 피드 연관도)를 더한 값
 * - sortPublishedAt: 정렬용 게시일(Feed.getSortPublishedAt). 게시일을 모르면 Feed.UNKNOWN_PUBLISHED_AT
 */
public record FeedScore(Long feedId, Long score, LocalDateTime sortPublishedAt) {
}
