package com.trendizm.backend.feed.application.dto;

/**
 * 관리자 피드에 붙은 클러스터 하나. 연관도(relevance)가 클수록 영상의 중심 내용에 가깝다.
 * isPublic이 true면 회원 피드 목록에 쓰는 공개 클러스터다
 */
public record FeedAdminClusterResponse(String name, int relevance, boolean isPublic) {
}
