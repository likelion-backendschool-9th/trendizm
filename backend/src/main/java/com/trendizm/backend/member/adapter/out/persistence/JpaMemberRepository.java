package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberStatusCount;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.MemberStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** MemberRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 MemberRepository만 알고 이 인터페이스는 모른다. */
public interface JpaMemberRepository extends JpaRepository<Member, Long>, MemberRepository {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :id")
    Optional<Member> findByIdForUpdate(@Param("id") Long id);

    /** 같은 트랜잭션에서 먼저 읽은 회원이 탈퇴 상태로 남지 않게 영속성 컨텍스트를 비운다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Member m set m.deletedAt = null where m.id = :id and m.anonymizedAt is null")
    int restoreIfNotAnonymized(@Param("id") Long id);

    /** 양쪽을 모두 DB에서 소문자로 바꾼다. 검색어만 자바에서 바꾸면 두 결과가 다른 글자(예: İ)를 찾지 못한다 */
    @Override
    @Query("""
            select m from Member m
            where m.deletedAt is null and m.status in :statuses
              and (lower(m.nickname) like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()}
                   or m.email like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()})
            """)
    Page<Member> searchNotWithdrawn(@Param("statuses") Collection<MemberStatus> statuses,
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
