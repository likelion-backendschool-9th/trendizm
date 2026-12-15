package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Cluster;

/** 클러스터 하나. isPublic이 true면 모든 사람(비로그인 포함)의 피드 목록에 이 클러스터의 피드가 나온다 */
public record FeedsClustersResponse(Long id, String name, boolean isPublic) {

    public static FeedsClustersResponse from(Cluster cluster) {
        return new FeedsClustersResponse(cluster.getId(), cluster.getName(), cluster.isPublic());
    }
}
