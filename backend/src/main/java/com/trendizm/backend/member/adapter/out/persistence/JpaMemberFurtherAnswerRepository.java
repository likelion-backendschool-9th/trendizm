package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.FurtherAnswerRow;
import com.trendizm.backend.member.application.port.out.MemberFurtherAnswerRepository;
import com.trendizm.backend.member.domain.entity.MemberFurtherAnswer;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** MemberFurtherAnswerRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaMemberFurtherAnswerRepository
        extends JpaRepository<MemberFurtherAnswer, Long>, MemberFurtherAnswerRepository {

    /** 지운 뒤 같은 트랜잭션에서 다시 넣으므로, 쿼리 하나로 지우고(엔티티를 하나씩 읽지 않는다) 남은 엔티티를 비운다 */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from MemberFurtherAnswer a where a.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);

    @Override
    @Query("""
            select new com.trendizm.backend.member.application.port.out.FurtherAnswerRow(a.userId, q.code, o.label)
            from MemberFurtherAnswer a, FurtherQuestionOption o, FurtherQuestion q
            where a.optionId = o.id and o.questionId = q.id
              and a.userId in :userIds and q.code in :codes and o.noAnswer = false
            """)
    List<FurtherAnswerRow> findAnswerLabels(@Param("userIds") Collection<Long> userIds,
                                            @Param("codes") Collection<String> codes);
}
