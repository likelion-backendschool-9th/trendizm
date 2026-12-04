package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.MemberSanctionRepository;
import com.trendizm.backend.member.domain.entity.MemberSanction;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** MemberSanctionRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaMemberSanctionRepository extends JpaRepository<MemberSanction, Long>, MemberSanctionRepository {

    /** 제한 중인지는 MemberSanction.isActive와 같은 조건이다 */
    @Override
    @Query("""
            select s from MemberSanction s
            where s.userId in :userIds and s.releasedAt is null and (s.endsAt is null or s.endsAt > :now)
            """)
    List<MemberSanction> findActive(@Param("userIds") Collection<Long> userIds, @Param("now") LocalDateTime now);
}
