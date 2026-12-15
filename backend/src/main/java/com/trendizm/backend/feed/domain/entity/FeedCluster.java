package com.trendizm.backend.feed.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * feed_clusters 테이블. 피드와 클러스터를 잇는다. 피드 하나에 같은 클러스터는 한 번만 잇는다.
 * 피드(feeds)와 클러스터(clusters)는 엔티티를 참조하지 않고 id만 저장한다.
 * relevance는 그 클러스터가 영상의 중심 내용과 얼마나 가까운지(1~100, 클수록 중심 요소)다. 피드 수집 때 Gemini가 정하고,
 * 피드마다 높은 순으로 MAX_PER_FEED개까지만 저장한다(FeedCollectServiceImpl).
 * cluster_id 인덱스는 클러스터로 피드를 찾을 때(피드 목록, 클러스터별 피드 수) 쓴다.
 */
@Entity
@Table(name = "feed_clusters",
        uniqueConstraints = @UniqueConstraint(name = "uk_feed_clusters_feed_cluster",
                columnNames = {"feed_id", "cluster_id"}),
        indexes = @Index(name = "idx_feed_clusters_cluster", columnList = "cluster_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedCluster {

    /** 연관도 범위. user_clusters의 연관도(UserCluster)도 같은 범위다 */
    public static final int RELEVANCE_MIN = 1;
    public static final int RELEVANCE_MAX = 100;

    /** 피드 하나에 잇는 클러스터 최대 수. 파이프라인(feed_pipeline.py MAX_CLUSTERS)과 같다 */
    public static final int MAX_PER_FEED = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long feedId;

    @Column(nullable = false)
    private Long clusterId;

    @Column(nullable = false)
    private Integer relevance;

    private FeedCluster(Long feedId, Long clusterId, int relevance) {
        this.feedId = Objects.requireNonNull(feedId, "feedId");
        this.clusterId = Objects.requireNonNull(clusterId, "clusterId");
        this.relevance = checkRelevance(relevance);
    }

    /** 연관도가 RELEVANCE_MIN~RELEVANCE_MAX가 아니면 IllegalArgumentException */
    public static FeedCluster create(Long feedId, Long clusterId, int relevance) {
        return new FeedCluster(feedId, clusterId, relevance);
    }

    public static boolean isValidRelevance(int relevance) {
        return relevance >= RELEVANCE_MIN && relevance <= RELEVANCE_MAX;
    }

    static int checkRelevance(int relevance) {
        if (!isValidRelevance(relevance)) {
            throw new IllegalArgumentException("연관도는 " + RELEVANCE_MIN + "~" + RELEVANCE_MAX + "여야 합니다: " + relevance);
        }
        return relevance;
    }
}
