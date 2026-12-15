package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * UserClusterRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 UserClusterRepository만 안다.
 * 쿼리는 out 포트에 JPA를 노출하지 않으려고 여기에 둔다.
 */
public interface JpaUserClusterRepository extends JpaRepository<UserCluster, Long>, UserClusterRepository {

    /** (user_id, cluster_id) 유니크 제약에 걸리면 넣지 않는다. 충돌 대상을 적지 않은 형태는 H2도 지원한다 */
    @Override
    @Modifying
    @Query(value = """
            INSERT INTO user_clusters (user_id, cluster_id, relevance)
            VALUES (:userId, :clusterId, :relevance)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("clusterId") Long clusterId,
                       @Param("relevance") int relevance);

    /** 한 번에 지운다(이름 규칙 deleteBy는 한 줄씩 읽고 지워서, 그사이 다른 계산이 지운 줄이 있으면 실패한다) */
    @Override
    @Modifying
    @Query("delete from UserCluster uc where uc.userId = :userId and uc.clusterId in :clusterIds")
    int deleteByUserIdAndClusterIdIn(@Param("userId") Long userId, @Param("clusterIds") Collection<Long> clusterIds);

    @Override
    @Query("select count(uc) from UserCluster uc join Cluster c on c.id = uc.clusterId"
            + " where uc.userId = :userId and (c.isPublic = true or c.id in :preferenceClusterIds)")
    long countOpenByUserId(@Param("userId") Long userId,
                           @Param("preferenceClusterIds") Collection<Long> preferenceClusterIds);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("delete from UserCluster uc where uc.userId = :userId")
    int deleteAllOfUser(@Param("userId") Long userId);
}
