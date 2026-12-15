package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * ClusterRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 ClusterRepository만 안다.
 * 이름으로 만들 수 없는 쿼리는 out 포트에 JPA를 노출하지 않으려고 여기에 둔다.
 */
public interface JpaClusterRepository extends JpaRepository<Cluster, Long>, ClusterRepository {

    @Override
    @Query("select c from Cluster c join FeedCluster fc on fc.clusterId = c.id join Feed f on f.id = fc.feedId"
            + " where c.isPublic = true and f.status = :status"
            + " group by c order by count(f) desc, c.id desc")
    List<Cluster> findPublicOrderByFeedCount(@Param("status") FeedStatus status, Pageable pageable);

    /**
     * 목록의 ContainingIgnoreCase와 같이 양쪽을 UPPER로 비교하고, 이스케이프 문자는 역슬래시다.
     * current가 아닌 행(이미 target인 것)은 빠진다.
     */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Cluster c
            set c.isPublic = :target
            where c.isPublic = :current
              and upper(c.name) like upper(:pattern) escape '\\'
            """)
    int updatePublicByNamePattern(@Param("target") boolean target, @Param("current") boolean current,
                                  @Param("pattern") String pattern);
}
