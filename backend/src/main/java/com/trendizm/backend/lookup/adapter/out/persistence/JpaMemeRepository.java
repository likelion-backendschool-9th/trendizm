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
