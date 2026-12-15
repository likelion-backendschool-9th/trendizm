package com.trendizm.backend.feed.application.dto;

/**
 * 회원의 알고리즘 클러스터 하나. 회원 클러스터(user_clusters)의 연관도에 클러스터(clusters)의 이름을 붙인다.
 * id는 클러스터 id(clusters.id)이고, 설정을 바꿀 때 이 id 목록을 보낸다. relevance는 회원 관심과의 연관도(1~100, 클수록 우선)다.
 */
public record FeedsClustersMeResponse(Long id, String name, int relevance) {
}
