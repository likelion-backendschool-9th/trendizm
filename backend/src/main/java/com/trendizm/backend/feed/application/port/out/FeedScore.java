package com.trendizm.backend.feed.application.port.out;

import java.time.LocalDateTime;

/**
 * 개인화 목록의 피드 하나와 정렬 값(FeedRepository.findPersonalFeedScores).
 * - score: 피드에 이은 클러스터 중 회원 클러스터와 맞는 것마다 (회원 연관도 × 피드 연관도)를 더한 값
 * - sortPublishedAt: 게시일. 없으면 FeedRepository.OLDEST
 */
public record FeedScore(Long feedId, Long score, LocalDateTime sortPublishedAt) {
}
