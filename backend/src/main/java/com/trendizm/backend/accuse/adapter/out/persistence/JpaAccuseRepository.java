package com.trendizm.backend.accuse.adapter.out.persistence;

import com.trendizm.backend.accuse.application.port.out.AccuseReasonCount;
import com.trendizm.backend.accuse.application.port.out.AccuseRepository;
import com.trendizm.backend.accuse.application.port.out.ClosedAccuseAction;
import com.trendizm.backend.accuse.application.port.out.ClosedAccuseTarget;
import com.trendizm.backend.accuse.application.port.out.OpenAccuseCount;
import com.trendizm.backend.accuse.application.port.out.TargetAccuseCount;
import com.trendizm.backend.accuse.domain.entity.Accuse;
import com.trendizm.backend.accuse.domain.enums.AccuseCloseAction;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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
            select new com.trendizm.backend.accuse.application.port.out.TargetAccuseCount(a.targetId, count(a))
            from Accuse a
            where a.target = :target and a.closedAt is null and a.targetId in :targetIds
            group by a.targetId
            """)
    List<TargetAccuseCount> countOpenGroupByTargetId(@Param("target") String target,
                                                     @Param("targetIds") Collection<Long> targetIds);

    /** INDEX(target, closed_at, target_id)를 탄다 */
    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.TargetAccuseCount(a.targetId, count(a))
            from Accuse a
            where a.target = :target and a.closedAt is null
            group by a.targetId
            """)
    List<TargetAccuseCount> countOpenGroupByTargetIdOf(@Param("target") String target);

    /** INDEX(target, closed_at, target_id)를 탄다 */
    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.OpenAccuseCount(
                a.target, a.targetId, count(a), min(a.createdAt), max(a.createdAt))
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
            select new com.trendizm.backend.accuse.application.port.out.AccuseReasonCount(
                a.target, a.targetId, a.reason, count(a))
            from Accuse a
            where a.target in :targets and a.closedAt is null and a.targetId in :targetIds
            group by a.target, a.targetId, a.reason
            """)
    List<AccuseReasonCount> findOpenReasonCounts(@Param("targets") Collection<String> targets,
                                               @Param("targetIds") Collection<Long> targetIds);

    /** INDEX(target, closed_at, target_id)에서 기간에 드는 신고만 읽는다 */
    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.ClosedAccuseTarget(
                a.target, a.targetId, max(a.closedAt))
            from Accuse a
            where a.target in :targets and a.closedAt >= :since
            group by a.target, a.targetId
            order by max(a.closedAt) desc, a.target asc, a.targetId desc
            """)
    List<ClosedAccuseTarget> findClosedAccuseTargets(@Param("targets") Collection<String> targets,
                                                     @Param("since") LocalDateTime since, Pageable pageable);

    @Override
    @Query("""
            select count(distinct a.targetId) from Accuse a
            where a.target in :targets and a.closedAt >= :since
            group by a.target
            """)
    List<Long> countClosedTargetsGroupByTarget(@Param("targets") Collection<String> targets,
                                               @Param("since") LocalDateTime since);

    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.AccuseReasonCount(
                a.target, a.targetId, a.reason, count(a))
            from Accuse a
            where a.target in :targets and a.closedAt is not null and a.targetId in :targetIds
            group by a.target, a.targetId, a.reason
            """)
    List<AccuseReasonCount> findClosedReasonCounts(@Param("targets") Collection<String> targets,
                                                   @Param("targetIds") Collection<Long> targetIds);

    @Override
    @Query("""
            select new com.trendizm.backend.accuse.application.port.out.ClosedAccuseAction(
                a.target, a.targetId, a.closedAt, a.closeAction)
            from Accuse a
            where a.target in :targets and a.closedAt is not null and a.targetId in :targetIds
            group by a.target, a.targetId, a.closedAt, a.closeAction
            """)
    List<ClosedAccuseAction> findClosedActions(@Param("targets") Collection<String> targets,
                                               @Param("targetIds") Collection<Long> targetIds);

    /** INDEX(target_user_id, closed_at)로 그 회원의 신고만 읽는다 */
    @Override
    @Query("""
            select count(distinct a.targetId) from Accuse a
            where a.targetUserId = :targetUserId and a.closeAction in :closeActions
            group by a.target
            """)
    List<Long> countClosedTargetsOfUserGroupByTarget(@Param("targetUserId") Long targetUserId,
                                                     @Param("closeActions") Collection<AccuseCloseAction> closeActions);

    /**
     * 대기 신고만 닫는다. clearAutomatically는 켜지 않는다.
     * 부르는 쪽이 같은 트랜잭션에서 다른 엔티티를 바꾼 뒤(예: Meme.hide()) 부르므로,
     * 영속성 컨텍스트를 비우면 그 변경이 사라질 수 있다. flushAutomatically로 그 변경을 먼저 내보낸다
     */
    @Override
    @Modifying(flushAutomatically = true)
    @Query("""
            update Accuse a
            set a.closedAt = :closedAt, a.closeAction = :action
            where a.target = :target and a.targetId = :targetId and a.closedAt is null
            """)
    int closeOpen(@Param("target") String target, @Param("targetId") Long targetId,
                  @Param("action") AccuseCloseAction action, @Param("closedAt") LocalDateTime closedAt);
}
