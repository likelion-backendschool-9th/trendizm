package com.trendizm.backend.accuse.application.port.out;

import com.trendizm.backend.accuse.domain.entity.Accuse;
import com.trendizm.backend.accuse.domain.enums.AccuseCloseAction;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaAccuseRepository (Spring Data가 자동 구현) */
public interface AccuseRepository {

    /** 바로 INSERT해서 (target, target_id, user_id) UNIQUE 위반을 이 자리에서 알 수 있게 한다 */
    Accuse saveAndFlush(Accuse accuse);

    boolean existsByTargetAndTargetIdAndUserId(String target, Long targetId, Long userId);

    /** 대상들 중 신고된 것이 있는지(처리된 신고 포함) */
    boolean existsByTargetAndTargetIdIn(String target, Collection<Long> targetIds);

    /** 대상들 중 회원이 신고한 대상 id(처리된 신고 포함). 신고 내용은 읽지 않는다. UNIQUE(target, target_id, user_id) 인덱스를 탄다 */
    List<Long> findAccusedTargetIds(String target, Collection<Long> targetIds, Long userId);

    /** 대상의 처리 대기 중인(closed_at이 null) 신고. INDEX(target, closed_at, target_id)를 탄다 */
    List<Accuse> findByTargetAndTargetIdAndClosedAtIsNull(String target, Long targetId);

    /**
     * 대상의 처리 대기 신고를 한 번에 닫고, 바뀐 행 수를 돌려준다.
     * 조건은 target, targetId, closed_at이 null인 행이다. 이미 다른 처리가 닫은 신고는 바꾸지 않는다.
     * 구현은 flush만 하고 영속성 컨텍스트는 비우지 않는다. 같은 트랜잭션에서 먼저 바꾼 다른 엔티티가 사라지지 않게 하기 위해서다
     */
    int closeOpen(String target, Long targetId, AccuseCloseAction action, LocalDateTime closedAt);

    /** 대상의 처리 대기 신고 수. 신고를 저장한 뒤 기준 수에 닿았는지 볼 때 쓴다 */
    long countByTargetAndTargetIdAndClosedAtIsNull(String target, Long targetId);

    /** target의 targetIds별 처리 대기 신고 수. 대기 신고가 없는 대상은 결과에 없다 */
    List<TargetAccuseCount> countOpenGroupByTargetId(String target, Collection<Long> targetIds);

    /** target에서 처리 대기 신고가 있는 대상 전부의 신고 수 */
    List<TargetAccuseCount> countOpenGroupByTargetIdOf(String target);

    /** 대상의 처리된 신고(closed_at이 있음) */
    List<Accuse> findByTargetAndTargetIdAndClosedAtIsNotNull(String target, Long targetId);

    /**
     * 여러 대상 테이블의 처리 대기 신고가 있는 대상을 신고 수가 많은 순(같으면 마지막 신고가 최근인 순, 그다음 테이블 이름 순,
     * 대상 id 큰 순)으로. 집계라서 메서드 이름으로 만들 수 없어 JpaAccuseRepository에 쿼리를 쓴다.
     * pageable은 offset·limit만 쓰고 정렬은 쓰지 않는다
     */
    List<OpenAccuseCount> findOpenAccuseCounts(Collection<String> targets, Pageable pageable);

    /** 처리 대기 신고가 있는 대상 수를 테이블별로 센다. 합이 전체 대상 수다 */
    List<Long> countOpenTargetsGroupByTarget(Collection<String> targets);

    /** 대상들의 처리 대기 신고를 사유별로 센다. 다른 테이블의 같은 id도 섞여 오므로 호출하는 쪽에서 거른다 */
    List<AccuseReasonCount> findOpenReasonCounts(Collection<String> targets, Collection<Long> targetIds);

    /** since 이후에 처리된 신고가 있는 대상을 최근 처리 순(같으면 테이블 이름 순, 대상 id 큰 순)으로. pageable 정렬은 쓰지 않는다 */
    List<ClosedAccuseTarget> findClosedAccuseTargets(Collection<String> targets, LocalDateTime since, Pageable pageable);

    /** since 이후에 처리된 신고가 있는 대상 수를 테이블별로 센다 */
    List<Long> countClosedTargetsGroupByTarget(Collection<String> targets, LocalDateTime since);

    /** 대상들의 처리된 신고(기간과 상관없이 전부)를 사유별로 센다. 다른 테이블의 같은 id도 섞여 오므로 호출하는 쪽에서 거른다 */
    List<AccuseReasonCount> findClosedReasonCounts(Collection<String> targets, Collection<Long> targetIds);

    /** 대상들에 한 처리를 시각·처리별로 하나씩. 다른 테이블의 같은 id도 섞여 오므로 호출하는 쪽에서 거른다 */
    List<ClosedAccuseAction> findClosedActions(Collection<String> targets, Collection<Long> targetIds);

    /** 한 회원이 받은 신고(그 회원의 글이 신고된 것). INDEX(target_user_id, closed_at)로 찾는다 */
    Page<Accuse> findByTargetUserId(Long targetUserId, Pageable pageable);

    long countByTargetUserIdAndClosedAtIsNull(Long targetUserId);

    /**
     * 한 회원의 글 중 closeActions로 닫힌 신고가 있는 글 수를 대상 테이블마다 하나씩. 신고가 여러 건인 글도 한 번만 센다.
     * 다른 테이블의 같은 id는 다른 글이라 테이블마다 따로 세고, 호출하는 쪽에서 더한다
     */
    List<Long> countClosedTargetsOfUserGroupByTarget(Long targetUserId, Collection<AccuseCloseAction> closeActions);
}
