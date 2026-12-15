package com.trendizm.backend.feed.application.dto;

/**
 * 관리자 클러스터 목록의 한 줄. isPublic이 true면 모든 사람(비로그인 포함)의 피드 목록에 이 클러스터의 피드가 나온다.
 * feedCount는 이은 피드 중 숨기지 않은(PUBLIC) 피드 수다. 공개할 클러스터를 고를 때 본다.
 */
public record AdminFeedsClustersResponse(Long id, String name, boolean isPublic, long feedCount) {
}
