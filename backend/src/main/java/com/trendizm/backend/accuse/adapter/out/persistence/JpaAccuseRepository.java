package com.trendizm.backend.accuse.adapter.out.persistence;

import com.trendizm.backend.accuse.application.port.out.AccuseRepository;
import com.trendizm.backend.accuse.application.port.out.OpenAccuseCount;
import com.trendizm.backend.accuse.application.port.out.OpenReasonCount;
import com.trendizm.backend.accuse.domain.entity.Accuse;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** AccuseRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaAccuseRepository extends JpaRepository<Accuse, Long>, AccuseRepository {

    @Override
    @Query("""
            select a.targetId from Accuse a
            where a.target = :target and a.targetId in :targetIds and a.userId = :userId
            """)
    List<Long> findAccusedTargetIds(@Param("target") String target,
                                    @Param("targetIds") Collection<Long> targetIds,
                                    @Param("userId") Long userId);

    /** INDEX(target, closed_at, target_id)를 탄다 */
    @Override
    @Query(value = """
            select new com.trendizm.backend.accuse.application.port.out.OpenAccuseCount(
                a.targetId, count(a), max(a.createdAt))
            from Accuse a
            where a.target = :target and a.closedAt is null
            group by a.targetId
            order by count(a) desc, max(a.createdAt) desc, a.targetId desc
            """,
            countQuery = """
            select count(distinct a.targetId) from Accuse a
            where a.target = :target and a.closedAt is null
            """)
    Page<OpenAccuseCount> findOpenAccuseCounts(@Param("target") String target, Pageable pageable);

    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.OpenReasonCount(a.targetId, a.reason, count(a))
            from Accuse a
            where a.target = :target and a.closedAt is null and a.targetId in :targetIds
            group by a.targetId, a.reason
            """)
    List<OpenReasonCount> findOpenReasonCounts(@Param("target") String target,
                                               @Param("targetIds") Collection<Long> targetIds);
}
