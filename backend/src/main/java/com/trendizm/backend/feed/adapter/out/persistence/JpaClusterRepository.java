package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import org.springframework.data.jpa.repository.JpaRepository;

/** ClusterRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 ClusterRepository만 안다. */
public interface JpaClusterRepository extends JpaRepository<Cluster, Long>, ClusterRepository {
}
