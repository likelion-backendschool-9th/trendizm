package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.external.ClusterFeedCount;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * FeedClusterRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 FeedClusterRepository만 안다.
 * 쿼리는 out 포트에 JPA를 노출하지 않으려고 여기에 둔다.
 */
public interface JpaFeedClusterRepository extends JpaRepository<FeedCluster, Long>, FeedClusterRepository {

    @Override
    @Query("select new com.trendizm.backend.feed.application.port.out.external.ClusterFeedCount(fc.clusterId, count(f))"
            + " from FeedCluster fc join Feed f on f.id = fc.feedId"
            + " where fc.clusterId in :clusterIds and f.status = :status"
            + " group by fc.clusterId")
    List<ClusterFeedCount> countFeedsByClusterIdIn(@Param("clusterIds") Collection<Long> clusterIds,
                                                   @Param("status") FeedStatus status);
}
