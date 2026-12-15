package com.trendizm.backend.feed.application.port.out.external;

/** 클러스터 하나에 이은 피드 수(FeedClusterRepository.countFeedsByClusterIdIn) */
public record ClusterFeedCount(Long clusterId, Long feedCount) {
}
