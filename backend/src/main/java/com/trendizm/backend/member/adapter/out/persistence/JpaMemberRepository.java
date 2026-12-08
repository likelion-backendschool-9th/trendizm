package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDateTime;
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
    @Query("select m.id from Member m where m.id in :ids and m.deletedAt is null")
    List<Long> findNotWithdrawnIdsByIdIn(@Param("ids") Collection<Long> ids);

    /**
     * 이메일은 저장할 때 소문자로 바꿔 두므로 칼럼은 다시 바꾸지 않는다.
     * 닉네임만 양쪽을 소문자로 바꾼다(회원 목록 검색과 같은 이유)
     */
    @Override
    @Query("""
            select m.id from Member m
            where lower(m.nickname) like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()}
               or m.email like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()}
            """)
    List<Long> findIdsByNicknameOrEmail(@Param("keyword") String keyword, Pageable pageable);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :id")
    Optional<Member> findByIdForUpdate(@Param("id") Long id);

    /** 같은 트랜잭션에서 먼저 읽은 회원이 탈퇴 상태로 남지 않게 영속성 컨텍스트를 비운다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Member m set m.deletedAt = null where m.id = :id and m.anonymizedAt is null")
    int restoreIfNotAnonymized(@Param("id") Long id);

    /** 같은 트랜잭션에서 먼저 읽은 회원이 옛 비밀번호로 남지 않게 영속성 컨텍스트를 비운다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Member m set m.password = :newPassword, m.credentialsChangedAt = :changedAt, m.updatedAt = :updatedAt
            where m.id = :id and m.password = :verifiedPassword and m.deletedAt is null
            """)
    int changePasswordIfUnchanged(@Param("id") Long id, @Param("verifiedPassword") String verifiedPassword,
                                  @Param("newPassword") String newPassword, @Param("changedAt") Instant changedAt,
                                  @Param("updatedAt") LocalDateTime updatedAt);

    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Member m set m.deletedAt = :deletedAt, m.credentialsChangedAt = :changedAt, m.updatedAt = :deletedAt
            where m.id = :id and m.password = :verifiedPassword and m.deletedAt is null
            """)
    int withdrawIfUnchanged(@Param("id") Long id, @Param("verifiedPassword") String verifiedPassword,
                            @Param("deletedAt") LocalDateTime deletedAt, @Param("changedAt") Instant changedAt);

    /**
     * 양쪽을 모두 DB에서 소문자로 바꾼다. 검색어만 자바에서 바꾸면 두 결과가 다른 글자(예: İ)를 찾지 못한다.
     * 제한 중인지는 MemberSanction.isActive와 같은 조건이다.
     * 하위 쿼리를 회원마다 실행하지 않고 한 번만 실행하도록 회원과 엮지 않는다(exists 대신 in)
     */
    @Override
    @Query("""
            select m from Member m
            where m.deletedAt is null
              and ((:active = true and :suspended = true)
                   or :suspended = (case when m.id in (
                        select s.userId from MemberSanction s
                        where s.releasedAt is null and (s.endsAt is null or s.endsAt > :now))
                      then true else false end))
              and (lower(m.nickname) like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()}
                   or m.email like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()})
            """)
    Page<Member> searchNotWithdrawn(@Param("active") boolean active, @Param("suspended") boolean suspended,
                                    @Param("now") LocalDateTime now, @Param("keyword") String keyword,
                                    Pageable pageable);

    @Override
    @Query("""
            select count(m) from Member m
            where m.deletedAt is null and m.id in (
                select s.userId from MemberSanction s
                where s.releasedAt is null and (s.endsAt is null or s.endsAt > :now))
            """)
    long countSuspended(@Param("now") LocalDateTime now);
}
