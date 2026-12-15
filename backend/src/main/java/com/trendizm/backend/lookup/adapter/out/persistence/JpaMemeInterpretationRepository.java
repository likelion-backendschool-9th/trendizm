package com.trendizm.backend.lookup.adapter.out.persistence;

import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.external.CountByKey;
import com.trendizm.backend.lookup.application.port.out.external.VoteCounts;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** MemeInterpretationRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 out 포트만 알고 이 인터페이스는 모른다. */
public interface JpaMemeInterpretationRepository
        extends JpaRepository<MemeInterpretation, Long>, MemeInterpretationRepository {

    /** 찬성 - 반대는 계산 값이라 메서드 이름 정렬로 만들 수 없어 JPQL로 쓴다 */
    @Override
    @Query("""
            select i from MemeInterpretation i
            where i.memeId = :memeId
              and i.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC
            order by (i.agreeCount - i.disagreeCount) desc, i.createdAt desc, i.id desc
            """)
    Page<MemeInterpretation> findByMemeIdOrderByTrust(@Param("memeId") Long memeId, Pageable pageable);

    /** 위와 같은 쿼리. List로 돌려주므로 count 쿼리가 나가지 않는다 */
    @Override
    @Query("""
            select i from MemeInterpretation i
            where i.memeId = :memeId
              and i.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC
            order by (i.agreeCount - i.disagreeCount) desc, i.createdAt desc, i.id desc
            """)
    List<MemeInterpretation> findTopByMemeIdOrderByTrust(@Param("memeId") Long memeId, Pageable pageable);

    /** 관리자 목록. 지운 의견(deletedAt)만 빼고 숨긴 의견은 남긴다. 정렬은 공개 목록과 같다 */
    @Override
    @Query("""
            select i from MemeInterpretation i
            where i.memeId = :memeId
              and i.deletedAt is null
            order by (i.agreeCount - i.disagreeCount) desc, i.createdAt desc, i.id desc
            """)
    List<MemeInterpretation> findByMemeIdAndDeletedAtIsNullOrderByTrust(@Param("memeId") Long memeId, Pageable pageable);

    /** 바꾼 뒤 영속성 컨텍스트를 비워서, 같은 트랜잭션에 남아 있던 엔티티가 옛 수를 들고 있지 않게 한다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MemeInterpretation i
            set i.agreeCount = i.agreeCount + :agreeDelta, i.disagreeCount = i.disagreeCount + :disagreeDelta
            where i.id = :id
            """)
    void addVoteCounts(@Param("id") Long id, @Param("agreeDelta") int agreeDelta,
                       @Param("disagreeDelta") int disagreeDelta);

    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MemeInterpretation i set i.status = :status"
            + " where i.id = :id and i.deletedAt is null and i.status <> :status")
    int changeStatus(@Param("id") Long id, @Param("status") MemeInterpretationStatus status);

    @Override
    @Query("""
            select new com.trendizm.backend.lookup.application.port.out.external.VoteCounts(i.agreeCount, i.disagreeCount)
            from MemeInterpretation i
            where i.id = :id
            """)
    Optional<VoteCounts> findVoteCountsById(@Param("id") Long id);

    @Override
    @Query("""
            select i from MemeInterpretation i
            where i.id in (
                select ranked.id from (
                    select o.id as id,
                           row_number() over (partition by o.memeId
                                              order by o.agreeCount desc, o.createdAt desc, o.id desc) as position
                    from MemeInterpretation o
                    where o.memeId in :memeIds
                      and o.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC
                ) ranked
                where ranked.position = 1)
            """)
    List<MemeInterpretation> findMostAgreedByMemeIds(@Param("memeIds") Collection<Long> memeIds);

    @Override
    @Query("""
            select new com.trendizm.backend.lookup.application.port.out.external.CountByKey(i.memeId, count(i))
            from MemeInterpretation i
            where i.memeId in :memeIds
              and i.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC
            group by i.memeId
            """)
    List<CountByKey> countPublicGroupByMemeId(@Param("memeIds") Collection<Long> memeIds);

    @Override
    @Query("""
            select new com.trendizm.backend.lookup.application.port.out.external.CountByKey(i.userId, count(i))
            from MemeInterpretation i
            where i.userId in :userIds and i.deletedAt is null
            group by i.userId
            """)
    List<CountByKey> countGroupByUserId(@Param("userIds") Collection<Long> userIds);
}
