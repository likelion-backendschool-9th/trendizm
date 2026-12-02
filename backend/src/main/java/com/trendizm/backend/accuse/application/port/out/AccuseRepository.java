package com.trendizm.backend.accuse.application.port.out;

import com.trendizm.backend.accuse.domain.entity.Accuse;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaAccuseRepository (Spring Data가 자동 구현) */
public interface AccuseRepository {

    /** 바로 INSERT해서 (target, target_id, user_id) UNIQUE 위반을 이 자리에서 알 수 있게 한다 */
    Accuse saveAndFlush(Accuse accuse);

    boolean existsByTargetAndTargetIdAndUserId(String target, Long targetId, Long userId);

    /** 대상들 중 회원이 신고한 대상 id(처리된 신고 포함). 신고 내용은 읽지 않는다. UNIQUE(target, target_id, user_id) 인덱스를 탄다 */
    List<Long> findAccusedTargetIds(String target, Collection<Long> targetIds, Long userId);

    /** 대상의 처리 대기 중인(closed_at이 null) 신고. INDEX(target, closed_at, target_id)를 탄다 */
    List<Accuse> findByTargetAndTargetIdAndClosedAtIsNull(String target, Long targetId);

    /** 대상의 처리 대기 신고 수. 신고를 저장한 뒤 기준 수에 닿았는지 볼 때 쓴다 */
    long countByTargetAndTargetIdAndClosedAtIsNull(String target, Long targetId);

    /**
     * 처리 대기 신고가 있는 대상들을 신고 수가 많은 순(같으면 마지막 신고가 최근인 순, 그다음 대상 id 큰 순)으로.
     * 집계라서 메서드 이름으로 만들 수 없어 JpaAccuseRepository에 쿼리를 쓴다. pageable의 정렬은 쓰지 않는다
     */
    Page<OpenAccuseCount> findOpenAccuseCounts(String target, Pageable pageable);

    /** 대상들의 처리 대기 신고를 사유별로 센다 */
    List<OpenReasonCount> findOpenReasonCounts(String target, Collection<Long> targetIds);
}
