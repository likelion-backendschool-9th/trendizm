package com.trendizm.backend.feed.application.dto;

/**
 * GET /api/feeds/clusters/preview 응답. 클러스터 하나.
 * isPublic이 true면 모든 사람(비로그인 포함)의 피드 목록에 이 클러스터의 피드가 나온다.
 * mine은 로그인 회원이면 true(회원 클러스터)나 false(남는 자리를 채운 인기 클러스터)이고, 비로그인이면 null이다
 */
public record FeedsClustersPreviewResponse(Long id, String name, boolean isPublic, Boolean mine) {
}
