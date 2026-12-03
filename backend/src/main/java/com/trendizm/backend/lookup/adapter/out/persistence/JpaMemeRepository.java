package com.trendizm.backend.lookup.adapter.out.persistence;

import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.MemeStatusCount;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** MemeRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 MemeRepository만 알고 이 인터페이스는 모른다. */
public interface JpaMemeRepository extends JpaRepository<Meme, Long>, MemeRepository {

    /** 문서 하나의 공개 의견 */
    String PUBLIC_OPINIONS = "from MemeInterpretation i where i.memeId = m.id"
            + " and i.status = com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus.PUBLIC";

    /**
     * 출처 주소의 호스트 앞에 점을 붙인 값. 예: https://lite.tiktok.com/t/1 → .lite.tiktok.com
     * 점을 붙여서 '%.tiktok.com'으로 하위 주소까지 찾고, nottiktok.com은 걸리지 않게 한다.
     * 정규화한 주소는 "https://"(8글자)로 시작하므로 9번째 글자부터 다음 '/'·'?'·':' 앞까지가 호스트다.
     * greatest: 8글자가 안 되는 값이 들어 있어도 길이가 음수가 되어 PostgreSQL에서 오류가 나지 않게 한다
     */
    String HOST = "concat('.', substring(m.sourceUrl, 9,"
            + " greatest(locate('/', concat(replace(replace(m.sourceUrl, '?', '/'), ':', '/'), '/'), 9) - 9, 0)))";

    /** 출처 사이트. 값은 MemeSite의 slug와 같고, 도메인은 frontend/lib/platform.ts와 맞춘다 */
    String SITE = "case"
            + " when " + HOST + " like '%.youtube.com' or " + HOST + " like '%.youtu.be' then 'youtube'"
            + " when " + HOST + " like '%.instagram.com' then 'instagram'"
            + " when " + HOST + " like '%.tiktok.com' then 'tiktok'"
            + " when " + HOST + " like '%.threads.com' or " + HOST + " like '%.threads.net' then 'threads'"
            + " when " + HOST + " like '%.x.com' or " + HOST + " like '%.twitter.com' then 'x'"
            + " else 'other' end";

    /** 공개 의견이 있는 문서 목록의 조건. locate는 like와 달리 %·_를 글자 그대로 찾고, 빈 문자열은 모든 단어에서 찾는다 */
    String WITH_OPINIONS = "from Meme m where m.status in :statuses and locate(:keyword, m.word) > 0"
            + " and (:site = 'all' or " + SITE + " = :site)"
            + " and exists (select 1 " + PUBLIC_OPINIONS + ")";

    @Override
    @Query(value = "select m " + WITH_OPINIONS + " order by m.createdAt desc, m.id desc",
            countQuery = "select count(m) " + WITH_OPINIONS)
    Page<Meme> findWithOpinionsOrderByLatest(@Param("statuses") Collection<MemeStatus> statuses,
            @Param("keyword") String keyword, @Param("site") String site, Pageable pageable);

    @Override
    @Query(value = "select m " + WITH_OPINIONS
            + " order by (select count(i) " + PUBLIC_OPINIONS + ") desc, m.createdAt desc, m.id desc",
            countQuery = "select count(m) " + WITH_OPINIONS)
    Page<Meme> findWithOpinionsOrderByOpinionCount(@Param("statuses") Collection<MemeStatus> statuses,
            @Param("keyword") String keyword, @Param("site") String site, Pageable pageable);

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
            select new com.trendizm.backend.lookup.application.port.out.MemeStatusCount(m.status, count(m))
            from Meme m
            group by m.status
            """)
    List<MemeStatusCount> countGroupByStatus();
}
