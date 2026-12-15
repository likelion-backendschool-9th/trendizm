package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Cluster;

/**
 * POST /api/admin/feeds/clusters/close 응답. 클러스터 목록(GET /api/feeds/clusters)의 한 줄과 같은 모양이다.
 * 클러스터 하나. isPublic이 true면 모든 사람(비로그인 포함)의 피드 목록에 이 클러스터의 피드가 나온다
 */
public record AdminFeedsClustersCloseResponse(Long id, String name, boolean isPublic) {

    public static AdminFeedsClustersCloseResponse from(Cluster cluster) {
        return new AdminFeedsClustersCloseResponse(cluster.getId(), cluster.getName(), cluster.isPublic());
    }
}
