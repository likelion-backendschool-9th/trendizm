package com.trendizm.backend.accuse.adapter.out.persistence;

import com.trendizm.backend.accuse.application.port.out.AccuseRepository;
import com.trendizm.backend.accuse.application.port.out.ClosedAccuseCount;
import com.trendizm.backend.accuse.application.port.out.OpenAccuseCount;
import com.trendizm.backend.accuse.application.port.out.OpenReasonCount;
import com.trendizm.backend.accuse.domain.entity.Accuse;
import java.util.Collection;
import java.util.List;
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
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.OpenAccuseCount(
                a.target, a.targetId, count(a), max(a.createdAt))
            from Accuse a
            where a.target in :targets and a.closedAt is null
            group by a.target, a.targetId
            order by count(a) desc, max(a.createdAt) desc, a.target asc, a.targetId desc
            """)
    List<OpenAccuseCount> findOpenAccuseCounts(@Param("targets") Collection<String> targets, Pageable pageable);

    @Override
    @Query("""
            select count(distinct a.targetId) from Accuse a
            where a.target in :targets and a.closedAt is null
            group by a.target
            """)
    List<Long> countOpenTargetsGroupByTarget(@Param("targets") Collection<String> targets);

    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.OpenReasonCount(
                a.target, a.targetId, a.reason, count(a))
            from Accuse a
            where a.target in :targets and a.closedAt is null and a.targetId in :targetIds
            group by a.target, a.targetId, a.reason
            """)
    List<OpenReasonCount> findOpenReasonCounts(@Param("targets") Collection<String> targets,
                                               @Param("targetIds") Collection<Long> targetIds);

    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.ClosedAccuseCount(
                a.target, a.targetId, count(a), max(a.closedAt))
            from Accuse a
            where a.target in :targets and a.closedAt is not null
            group by a.target, a.targetId
            order by max(a.closedAt) desc, a.target asc, a.targetId desc
            """)
    List<ClosedAccuseCount> findClosedAccuseCounts(@Param("targets") Collection<String> targets, Pageable pageable);

    @Override
    @Query("""
            select count(distinct a.targetId) from Accuse a
            where a.target in :targets and a.closedAt is not null
            group by a.target
            """)
    List<Long> countClosedTargetsGroupByTarget(@Param("targets") Collection<String> targets);
}
