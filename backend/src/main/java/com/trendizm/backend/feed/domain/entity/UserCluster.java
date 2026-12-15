package com.trendizm.backend.feed.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * user_clusters 테이블. 회원의 알고리즘 클러스터(회원과 클러스터를 잇는다). 회원 하나에 같은 클러스터는 한 번만 잇는다.
 * 회원이 누른 피드(feed_clicks)로 계산한다(FeedClickServiceImpl). 회원마다 연관도가 높은 MAX_PER_USER개까지 둔다.
 * relevance는 회원 관심과의 연관도(1~100, 클수록 우선)다. 최근에 누른 피드에서 클러스터마다 (피드 연관도 × 누른 횟수)를 더하고,
 * 가장 높은 클러스터를 100으로 맞춘 값이다. id는 관리용 번호이고 순서에 뜻이 없다.
 * 회원이 클러스터 설정 화면에서 직접 바꿀 수도 있다(UserClusterServiceImpl, 새로 넣은 클러스터는 100).
 * 직접 바꾼 줄을 따로 표시하지 않으므로, 그 뒤 클릭을 반영하면 클릭으로 다시 계산해 덮어쓴다.
 * 회원과 클러스터(clusters)는 엔티티를 참조하지 않고 id만 저장한다(회원은 다른 도메인이다).
 */
@Entity
@Table(name = "user_clusters",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_clusters_user_cluster",
                columnNames = {"user_id", "cluster_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserCluster {

    /** 회원 하나에 두는 클러스터 최대 수 */
    public static final int MAX_PER_USER = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long clusterId;

    /** 범위는 FeedCluster.RELEVANCE_MIN~RELEVANCE_MAX */
    @Column(nullable = false)
    private Integer relevance;

    private UserCluster(Long userId, Long clusterId, int relevance) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.clusterId = Objects.requireNonNull(clusterId, "clusterId");
        this.relevance = FeedCluster.checkRelevance(relevance);
    }

    /** 연관도가 1~100이 아니면 IllegalArgumentException */
    public static UserCluster create(Long userId, Long clusterId, int relevance) {
        return new UserCluster(userId, clusterId, relevance);
    }

    /** 다시 계산한 연관도로 바꾼다. 1~100이 아니면 IllegalArgumentException */
    public void changeRelevance(int relevance) {
        this.relevance = FeedCluster.checkRelevance(relevance);
    }
}
