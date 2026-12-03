package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.CountByKey;
import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemQuestionRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaItemQuestionRepository extends JpaRepository<ItemQuestion, Long>, ItemQuestionRepository {

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.CountByKey(q.userId, count(q))
            from ItemQuestion q
            where q.userId in :userIds
            group by q.userId
            """)
    List<CountByKey> countGroupByUserId(@Param("userIds") Collection<Long> userIds);
}
