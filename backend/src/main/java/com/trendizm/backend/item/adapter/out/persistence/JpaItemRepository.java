package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.ItemRepository;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.external.ItemAdDisclosureRow;
import com.trendizm.backend.item.application.port.out.external.ItemPreviewRow;
import com.trendizm.backend.item.domain.entity.Item;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 ItemRepository만 알고 이 인터페이스는 모른다. */
public interface JpaItemRepository extends JpaRepository<Item, Long>, ItemRepository {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Item i where i.id = :id")
    Optional<Item> findByIdForUpdate(@Param("id") Long id);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(i.questionId, count(i))
            from Item i
            where i.questionId in :questionIds
              and i.status = com.trendizm.backend.item.domain.enums.ItemStatus.PUBLIC
            group by i.questionId
            """)
    List<CountByKey> countGroupByQuestionId(@Param("questionIds") Collection<Long> questionIds);

    @Override
    @Query("select i.id as id, i.adDisclosures as adDisclosures from Item i where i.id in :itemIds")
    List<ItemAdDisclosureRow> findAdDisclosures(@Param("itemIds") Collection<Long> itemIds);

    /**
     * 질문별로 추천 수를 세어 순위를 매기고(ROW_NUMBER) 상위 limit개만 남긴다. H2(테스트)와 PostgreSQL 모두 지원하는 문법이다.
     * 별칭은 ItemPreviewRow의 메서드 이름과 맞추려고 따옴표로 대소문자를 지킨다(PostgreSQL은 따옴표가 없으면 소문자로 바꾼다)
     */
    @Override
    @Query(value = """
            SELECT ranked.id AS "id", ranked.question_id AS "questionId",
                   ranked.target_age_group AS "targetAgeGroup", ranked.target_gender AS "targetGender",
                   ranked.like_count AS "likeCount"
            FROM (
                SELECT i.id, i.question_id, i.target_age_group, i.target_gender,
                       COUNT(l.id) AS like_count,
                       ROW_NUMBER() OVER (PARTITION BY i.question_id ORDER BY COUNT(l.id) DESC, i.id ASC) AS rn
                FROM items i
                LEFT JOIN item_likes l ON l.item_id = i.id
                WHERE i.question_id IN (:questionIds) AND i.status = 'PUBLIC'
                GROUP BY i.id, i.question_id, i.target_age_group, i.target_gender
            ) ranked
            WHERE ranked.rn <= :limit
            ORDER BY ranked.question_id, ranked.rn
            """, nativeQuery = true)
    List<ItemPreviewRow> findTopPreviews(@Param("questionIds") Collection<Long> questionIds, @Param("limit") int limit);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(i.userId, count(i))
            from Item i
            where i.userId in :userIds
            group by i.userId
            """)
    List<CountByKey> countGroupByUserId(@Param("userIds") Collection<Long> userIds);
}
