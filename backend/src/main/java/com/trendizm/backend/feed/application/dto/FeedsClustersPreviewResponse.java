package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Cluster;

/**
 * GET /api/feeds/clusters/preview 응답. 클러스터 목록(GET /api/feeds/clusters)의 한 줄과 같은 모양이다.
 * 클러스터 하나. isPublic이 true면 모든 사람(비로그인 포함)의 피드 목록에 이 클러스터의 피드가 나온다
 */
public record FeedsClustersPreviewResponse(Long id, String name, boolean isPublic) {

    public static FeedsClustersPreviewResponse from(Cluster cluster) {
        return new FeedsClustersPreviewResponse(cluster.getId(), cluster.getName(), cluster.isPublic());
    }
}
