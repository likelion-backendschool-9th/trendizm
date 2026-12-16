package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.external.ItemQuestionStatusCount;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import jakarta.persistence.LockModeType;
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

    /** 공개 글. 추천 수·좋아요 수 정렬이 이 조건을 같이 쓴다 */
    String PUBLIC = "q.status = com.trendizm.backend.item.domain.enums.ItemQuestionStatus.PUBLIC";

    /** 공개 추천 아이템 수 내림차순, 같으면 id 내림차순. 숨긴 아이템은 세지 않는다 */
    String ORDER_BY_RECOMMENDATIONS = """
            order by (select count(i) from Item i
                where i.questionId = q.id
                  and i.status = com.trendizm.backend.item.domain.enums.ItemStatus.PUBLIC) desc, q.id desc""";

    /** 좋아요 수 내림차순, 같으면 id 내림차순 */
    String ORDER_BY_LIKES = """
            order by (select count(l) from ItemQuestionLike l where l.questionId = q.id) desc, q.id desc""";

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " " + ORDER_BY_RECOMMENDATIONS,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC)
    Page<ItemQuestion> findPublicOrderByRecommendationCount(Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " and q.category = :category "
            + ORDER_BY_RECOMMENDATIONS,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC + " and q.category = :category")
    Page<ItemQuestion> findPublicByCategoryOrderByRecommendationCount(@Param("category") ItemCategory category,
                                                                      Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " and q.subcategory = :subcategory "
            + ORDER_BY_RECOMMENDATIONS,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC + " and q.subcategory = :subcategory")
    Page<ItemQuestion> findPublicBySubcategoryOrderByRecommendationCount(
            @Param("subcategory") ItemSubcategory subcategory, Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " and q.userId not in :userIds "
            + ORDER_BY_RECOMMENDATIONS,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC + " and q.userId not in :userIds")
    Page<ItemQuestion> findPublicByUserIdNotInOrderByRecommendationCount(@Param("userIds") Collection<Long> userIds,
                                                                         Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC
            + " and q.category = :category and q.userId not in :userIds " + ORDER_BY_RECOMMENDATIONS,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC
                    + " and q.category = :category and q.userId not in :userIds")
    Page<ItemQuestion> findPublicByCategoryAndUserIdNotInOrderByRecommendationCount(
            @Param("category") ItemCategory category, @Param("userIds") Collection<Long> userIds, Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC
            + " and q.subcategory = :subcategory and q.userId not in :userIds " + ORDER_BY_RECOMMENDATIONS,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC
                    + " and q.subcategory = :subcategory and q.userId not in :userIds")
    Page<ItemQuestion> findPublicBySubcategoryAndUserIdNotInOrderByRecommendationCount(
            @Param("subcategory") ItemSubcategory subcategory, @Param("userIds") Collection<Long> userIds,
            Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " " + ORDER_BY_LIKES,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC)
    Page<ItemQuestion> findPublicOrderByLikeCount(Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " and q.category = :category " + ORDER_BY_LIKES,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC + " and q.category = :category")
    Page<ItemQuestion> findPublicByCategoryOrderByLikeCount(@Param("category") ItemCategory category,
                                                            Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " and q.subcategory = :subcategory "
            + ORDER_BY_LIKES,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC + " and q.subcategory = :subcategory")
    Page<ItemQuestion> findPublicBySubcategoryOrderByLikeCount(@Param("subcategory") ItemSubcategory subcategory,
                                                               Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC + " and q.userId not in :userIds " + ORDER_BY_LIKES,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC + " and q.userId not in :userIds")
    Page<ItemQuestion> findPublicByUserIdNotInOrderByLikeCount(@Param("userIds") Collection<Long> userIds,
                                                               Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC
            + " and q.category = :category and q.userId not in :userIds " + ORDER_BY_LIKES,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC
                    + " and q.category = :category and q.userId not in :userIds")
    Page<ItemQuestion> findPublicByCategoryAndUserIdNotInOrderByLikeCount(@Param("category") ItemCategory category,
                                                                          @Param("userIds") Collection<Long> userIds,
                                                                          Pageable pageable);

    @Override
    @Query(value = "select q from ItemQuestion q where " + PUBLIC
            + " and q.subcategory = :subcategory and q.userId not in :userIds " + ORDER_BY_LIKES,
            countQuery = "select count(q) from ItemQuestion q where " + PUBLIC
                    + " and q.subcategory = :subcategory and q.userId not in :userIds")
    Page<ItemQuestion> findPublicBySubcategoryAndUserIdNotInOrderByLikeCount(
            @Param("subcategory") ItemSubcategory subcategory, @Param("userIds") Collection<Long> userIds,
            Pageable pageable);
}
