package com.trendizm.backend.feed.application.port.out;

import com.trendizm.backend.feed.application.port.out.external.ClusterFeedCount;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.util.Collection;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaFeedClusterRepository (Spring Data가 자동 구현) */
public interface FeedClusterRepository {

    FeedCluster save(FeedCluster feedCluster);

    /** 피드 하나에 이은 클러스터. id 순 */
    List<FeedCluster> findByFeedIdOrderByIdAsc(Long feedId);

    /** 피드 여러 개에 이은 클러스터. 순서는 정하지 않는다 */
    List<FeedCluster> findByFeedIdIn(Collection<Long> feedIds);

    /**
     * 클러스터마다 이은 피드 중 상태가 status인 피드 수. clusterIds는 비어 있으면 안 된다.
     * 이은 피드가 없는 클러스터는 결과에 없다. 구현은 JpaFeedClusterRepository의 @Query
     */
    List<ClusterFeedCount> countFeedsByClusterIdIn(Collection<Long> clusterIds, FeedStatus status);
}
