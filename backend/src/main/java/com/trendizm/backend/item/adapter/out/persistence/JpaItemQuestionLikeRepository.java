package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.ItemQuestionLikeRepository;
import com.trendizm.backend.item.domain.entity.ItemQuestionLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemQuestionLikeRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaItemQuestionLikeRepository
        extends JpaRepository<ItemQuestionLike, Long>, ItemQuestionLikeRepository {

    /**
     * (question_id, user_id) 유니크 제약에 걸리면 넣지 않는다. 충돌 대상을 적지 않은 형태는 H2도 지원한다.
     * 네이티브 INSERT라 JPA Auditing이 동작하지 않아서 created_at을 직접 채운다.
     */
    @Override
    @Modifying
    @Query(value = """
            INSERT INTO item_question_likes (question_id, user_id, created_at)
            VALUES (:questionId, :userId, CURRENT_TIMESTAMP)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("questionId") Long questionId, @Param("userId") Long userId);

    @Override
    @Modifying
    @Query("delete from ItemQuestionLike c where c.questionId = :questionId and c.userId = :userId")
    int deleteByQuestionIdAndUserId(@Param("questionId") Long questionId, @Param("userId") Long userId);
}
