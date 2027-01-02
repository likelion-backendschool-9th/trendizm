package com.trendizm.backend.lookup.adapter.out.persistence;

import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.MemeStatusCount;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.SourceSite;
import jakarta.persistence.LockModeType;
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

/** MemeRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 MemeRepository만 알고 이 인터페이스는 모른다. */
public interface JpaMemeRepository extends JpaRepository<Meme, Long>, MemeRepository {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Meme m where m.id = :id")
    Optional<Meme> findByIdForUpdate(@Param("id") Long id);

    /** DB 제약이 없어서 같은 단어·주소가 여러 개여도 먼저 만든 문서를 준다(findSamePost와 같다). 여러 개면 Optional 조회가 오류를 낸다 */
    String SAME_URL = "select m from Meme m where m.word = :word and m.sourceUrl = :sourceUrl order by m.id limit 1";

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(SAME_URL)
    Optional<Meme> findByWordAndSourceUrlForUpdate(@Param("word") String word, @Param("sourceUrl") String sourceUrl);

    @Override
    @Query(SAME_URL)
    Optional<Meme> findByWordAndSourceUrl(@Param("word") String word, @Param("sourceUrl") String sourceUrl);

    /** 출처 글이 같은 문서의 조건. anySubforum이면 게시판은 보지 않는다 */
    String SAME_POST = "m.sourceSite = :site and m.sourcePostId = :postId"
            + " and (:anySubforum = true or m.sourceSubforum = :subforum)";

    @Override
    @Query("select m from Meme m where m.word = :word and " + SAME_POST + " order by m.id")
    List<Meme> findByWordAndSourcePost(@Param("word") String word, @Param("site") SourceSite site,
            @Param("subforum") String subforum, @Param("postId") String postId, @Param("anySubforum") boolean anySubforum);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Meme m where m.word = :word and " + SAME_POST + " order by m.id")
    List<Meme> findByWordAndSourcePostForUpdate(@Param("word") String word, @Param("site") SourceSite site,
            @Param("subforum") String subforum, @Param("postId") String postId, @Param("anySubforum") boolean anySubforum);

    @Override
    @Query("select m from Meme m where m.status in :statuses and m.deletedAt is null and " + SAME_POST)
    Page<Meme> findAdminBySourcePost(@Param("statuses") Collection<MemeStatus> statuses, @Param("site") SourceSite site,
            @Param("subforum") String subforum, @Param("postId") String postId, @Param("anySubforum") boolean anySubforum,
            Pageable pageable);

    /** 같은 트랜잭션에서 먼저 읽은 문서가 지운 상태로 남지 않게 영속성 컨텍스트를 비운다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Meme m
            set m.userId = :userId, m.title = :title, m.status = :status, m.createdAt = :now, m.deletedAt = null
            where m.id = :id and m.deletedAt is not null
            """)
    int revive(@Param("id") Long id, @Param("userId") Long userId, @Param("title") String title,
               @Param("status") MemeStatus status, @Param("now") LocalDateTime now);

    /** 문서 하나의 공개 의견 */
    String PUBLIC_OPINIONS = "from MemeInterpretation i where i.memeId = m.id"
            + " and i.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC";

    /** 공개 의견이 있는 문서 목록의 조건. locate는 like와 달리 %·_를 글자 그대로 찾고, 빈 문자열은 모든 단어에서 찾는다 */
    String WITH_OPINIONS = "from Meme m where m.status in :statuses and locate(:keyword, m.word) > 0"
            + " and (:onlyUrl = '' or m.sourceUrl ilike regexp :onlyUrl)"
            + " and (:exceptUrl = '' or m.sourceUrl is null or not m.sourceUrl ilike regexp :exceptUrl)"
            + " and exists (select 1 " + PUBLIC_OPINIONS + ")";

    @Override
    @Query(value = "select m " + WITH_OPINIONS + " order by m.createdAt desc, m.id desc",
            countQuery = "select count(m) " + WITH_OPINIONS)
    Page<Meme> findWithOpinionsOrderByLatest(@Param("statuses") Collection<MemeStatus> statuses,
            @Param("keyword") String keyword, @Param("onlyUrl") String onlyUrl, @Param("exceptUrl") String exceptUrl, Pageable pageable);

    @Override
    @Query(value = "select m " + WITH_OPINIONS
            + " order by (select count(i) " + PUBLIC_OPINIONS + ") desc, m.createdAt desc, m.id desc",
            countQuery = "select count(m) " + WITH_OPINIONS)
    Page<Meme> findWithOpinionsOrderByOpinionCount(@Param("statuses") Collection<MemeStatus> statuses,
            @Param("keyword") String keyword, @Param("onlyUrl") String onlyUrl, @Param("exceptUrl") String exceptUrl, Pageable pageable);

    /** 의견 수는 다른 테이블을 세는 값이라 메서드 이름 정렬로 만들 수 없어 JPQL로 쓴다 */
    @Override
    @Query("""
            select m from Meme m
            where m.word = :word and m.status in :statuses
            order by (select count(i) from MemeInterpretation i
                      where i.memeId = m.id
                        and i.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC) desc,
                     m.createdAt desc, m.id desc
            """)
    Page<Meme> findByWordOrderByOpinionCount(@Param("word") String word,
                                             @Param("statuses") Collection<MemeStatus> statuses, Pageable pageable);

    @Override
    @Query("""
            select new com.trendizm.backend.lookup.application.port.out.external.MemeStatusCount(m.status, count(m))
            from Meme m
            where m.deletedAt is null
            group by m.status
            """)
    List<MemeStatusCount> countGroupByStatus();

    @Override
    @Query("""
            select distinct m.word from Meme m
            where m.word in :words and m.status in :statuses and m.deletedAt is null
            """)
    List<String> findWordsWithMemes(@Param("words") Collection<String> words,
                                    @Param("statuses") Collection<MemeStatus> statuses);
}
