package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.MemberSanction;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 구현체는 adapter/out/persistence/JpaMemberSanctionRepository */
public interface MemberSanctionRepository {

    MemberSanction save(MemberSanction sanction);

    Optional<MemberSanction> findByIdAndUserId(Long id, Long userId);

    /** 회원의 제재 이력. 최근 것부터 */
    List<MemberSanction> findByUserIdOrderByStartedAtDescIdDesc(Long userId);

    /** 회원들 중 now에 이용이 제한된 회원의 제재. 회원마다 하나뿐이다(제한 중에는 또 제한하지 않는다) */
    List<MemberSanction> findActive(Collection<Long> userIds, LocalDateTime now);
}
