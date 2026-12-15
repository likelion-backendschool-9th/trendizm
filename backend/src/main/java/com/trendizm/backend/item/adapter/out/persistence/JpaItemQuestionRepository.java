package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.external.ItemQuestionStatusCount;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemQuestionRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaItemQuestionRepository extends JpaRepository<ItemQuestion, Long>, ItemQuestionRepository {

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(q.userId, count(q))
            from ItemQuestion q
            where q.userId in :userIds
            group by q.userId
            """)
    List<CountByKey> countGroupByUserId(@Param("userIds") Collection<Long> userIds);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from ItemQuestion q where q.id = :id")
    Optional<ItemQuestion> findByIdForUpdate(@Param("id") Long id);

    /** 이미 읽어 둔 엔티티가 예전 조회수로 남지 않게 실행 전에 반영하고(flush) 실행 뒤에 비운다(clear) */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ItemQuestion q set q.viewCount = q.viewCount + 1 where q.id = :id")
    void increaseViewCount(@Param("id") Long id);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.ItemQuestionStatusCount(q.status, count(q))
            from ItemQuestion q
            group by q.status
            """)
    List<ItemQuestionStatusCount> countGroupByStatus();
}
