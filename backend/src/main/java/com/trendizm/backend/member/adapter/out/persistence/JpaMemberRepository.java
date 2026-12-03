package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberStatusCount;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.MemberStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** MemberRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 MemberRepository만 알고 이 인터페이스는 모른다. */
public interface JpaMemberRepository extends JpaRepository<Member, Long>, MemberRepository {

    @Override
    @Query("""
            select m from Member m
            where m.deletedAt is null and m.status in :statuses
              and (lower(m.nickname) like %:#{escape(#keyword)}% escape :#{escapeCharacter()}
                   or m.email like %:#{escape(#keyword)}% escape :#{escapeCharacter()})
            """)
    Page<Member> searchActiveAccounts(@Param("statuses") Collection<MemberStatus> statuses,
                                      @Param("keyword") String keyword, Pageable pageable);

    @Override
    @Query("""
            select new com.trendizm.backend.member.application.port.out.MemberStatusCount(m.status, count(m))
            from Member m
            where m.deletedAt is null
            group by m.status
            """)
    List<MemberStatusCount> countGroupByStatus();
}
