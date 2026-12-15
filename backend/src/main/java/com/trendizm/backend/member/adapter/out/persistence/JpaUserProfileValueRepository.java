package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.UserProfileValueRepository;
import com.trendizm.backend.member.application.port.out.external.ProfileValueRow;
import com.trendizm.backend.member.domain.entity.UserProfileValue;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** UserProfileValueRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaUserProfileValueRepository
        extends JpaRepository<UserProfileValue, Long>, UserProfileValueRepository {

    /** 쿼리 하나로 지우고(엔티티를 하나씩 읽지 않는다) 남은 엔티티를 비운다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from UserProfileValue v where v.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);

    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from UserProfileValue v where v.id in :ids")
    int deleteByIdIn(@Param("ids") Collection<Long> ids);

    /** 먼저 저장한 값부터(id 순서). 하나만 고르는 항목에 값이 여럿이면 호출하는 쪽이 첫 값을 쓴다 */
    @Override
    @Query("""
            select new com.trendizm.backend.member.application.port.out.external.ProfileValueRow(v.userId, a.attribute, v.value)
            from UserProfileValue v, UserProfileAttribute a
            where v.attributeId = a.id and v.userId in :userIds and a.attribute in :attributes
            order by v.id
            """)
    List<ProfileValueRow> findProfileValues(@Param("userIds") Collection<Long> userIds,
                                            @Param("attributes") Collection<String> attributes);

    /** 탈퇴한 회원(deleted_at이 있음)은 뺀다. 먼저 저장한 값부터(id 순서) */
    @Override
    @Query("""
            select new com.trendizm.backend.member.application.port.out.external.ProfileValueRow(v.userId, a.attribute, v.value)
            from UserProfileValue v, UserProfileAttribute a, Member m
            where v.attributeId = a.id and m.id = v.userId and m.deletedAt is null
              and v.userId in :userIds and a.attribute in :attributes
            order by v.id
            """)
    List<ProfileValueRow> findActiveProfileValues(@Param("userIds") Collection<Long> userIds,
                                                  @Param("attributes") Collection<String> attributes);
}
