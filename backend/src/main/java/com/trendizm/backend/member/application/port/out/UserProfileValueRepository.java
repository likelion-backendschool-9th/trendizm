package com.trendizm.backend.member.application.port.out;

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
     * 회원들이 항목(attributes)마다 고른 값별 회원 수. "응답하지 않음"류는 저장하지 않으므로 없다.
     * 같은 회원이 한 항목에 같은 값을 두 번 가질 수 없어서(unique: 회원·항목·값) 행 수가 곧 회원 수다
     */
    List<ProfileValueCount> countProfileValues(Collection<Long> userIds, Collection<String> attributes);
}
