package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.application.port.out.external.ProfileValueRow;
import com.trendizm.backend.member.domain.entity.UserProfileValue;
import java.util.Collection;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaUserProfileValueRepository */
public interface UserProfileValueRepository {

    <S extends UserProfileValue> List<S> saveAll(Iterable<S> values);

    List<UserProfileValue> findByUserId(Long userId);

    /** 그 회원의 값을 모두 지운다(탈퇴 회원 익명화). 지운 행 수 */
    int deleteByUserId(Long userId);

    /** 고른 행만 지운다. 다시 저장할 때 빠진 값을 지우는 데 쓴다. 지운 행 수 */
    int deleteByIdIn(Collection<Long> ids);

    /**
     * 회원들의 항목(attributes) 값. 먼저 저장한 값부터(id 순서). "응답하지 않음"류는 저장하지 않으므로 없다.
     * 다른 도메인에 회원 정보를 넘길 때(MemberService.findProfiles) 쓴다
     */
    List<ProfileValueRow> findProfileValues(Collection<Long> userIds, Collection<String> attributes);

    /**
     * 탈퇴하지 않은 회원들의 항목(attributes) 값. 먼저 저장한 값부터(id 순서). "응답하지 않음"류는 저장하지 않으므로 없다.
     * 여러 회원의 값을 모아 셀 때(MemberService.countProfileValues) 쓴다
     */
    List<ProfileValueRow> findActiveProfileValues(Collection<Long> userIds, Collection<String> attributes);
}
