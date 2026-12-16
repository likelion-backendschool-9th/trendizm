package com.trendizm.backend.item.application.port.out;

import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.external.ItemQuestionStatusCount;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemQuestionStatus;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaItemQuestionRepository (Spring Data가 자동 구현) */
public interface ItemQuestionRepository {

    ItemQuestion save(ItemQuestion question);

    Optional<ItemQuestion> findById(Long id);

    /** 질문 글을 잠가서 읽는다. 관리자 숨김이 겹쳐도 차례로 처리돼 상태 변화를 한 번만 판단한다 */
    Optional<ItemQuestion> findByIdForUpdate(Long id);

    /**
     * 조회수만 1 올린다. 엔티티로 올리면 동시에 본 사람이 덜 세지고, 그사이 관리자가 숨긴 글이 다시 공개로 저장될 수 있다.
     * 이미 읽은 엔티티에는 반영되지 않으므로 오른 값이 필요하면 다시 읽는다
     */
    void increaseViewCount(Long id);

    /** 관리자 신고 목록에 붙일 질문 글. 숨긴 글도 준다 */
    List<ItemQuestion> findByIdIn(Collection<Long> ids);

    /** 저장한 콘텐츠 목록에 붙일 질문 글. 주어진 상태(공개)인 글만 준다 */
    List<ItemQuestion> findByIdInAndStatus(Collection<Long> ids, ItemQuestionStatus status);

    Page<ItemQuestion> findByStatus(ItemQuestionStatus status, Pageable pageable);

    Page<ItemQuestion> findByStatusAndCategory(ItemQuestionStatus status, ItemCategory category, Pageable pageable);

    Page<ItemQuestion> findByStatusAndSubcategory(ItemQuestionStatus status, ItemSubcategory subcategory,
                                                  Pageable pageable);

    /** 공개 목록에서 차단한 회원의 글을 뺀다(보는 사람이 차단한 회원이 있을 때만 쓴다). userIds는 비우지 않는다 */
    Page<ItemQuestion> findByStatusAndUserIdNotIn(ItemQuestionStatus status, Collection<Long> userIds, Pageable pageable);

    Page<ItemQuestion> findByStatusAndCategoryAndUserIdNotIn(ItemQuestionStatus status, ItemCategory category,
                                                             Collection<Long> userIds, Pageable pageable);

    Page<ItemQuestion> findByStatusAndSubcategoryAndUserIdNotIn(ItemQuestionStatus status, ItemSubcategory subcategory,
                                                                Collection<Long> userIds, Pageable pageable);

    /**
     * 공개 글을 추천 아이템 수(공개만) 또는 좋아요 수로 정렬한다. 같으면 id 내림차순.
     * 정렬은 쿼리에 들어 있으므로 pageable에는 Sort를 넣지 않는다.
     * 숨긴 추천 아이템은 추천 수에 넣지 않는다. userIds는 비우지 않는다.
     */
    Page<ItemQuestion> findPublicOrderByRecommendationCount(Pageable pageable);

    Page<ItemQuestion> findPublicByCategoryOrderByRecommendationCount(ItemCategory category, Pageable pageable);

    Page<ItemQuestion> findPublicBySubcategoryOrderByRecommendationCount(ItemSubcategory subcategory, Pageable pageable);

    Page<ItemQuestion> findPublicByUserIdNotInOrderByRecommendationCount(Collection<Long> userIds, Pageable pageable);

    Page<ItemQuestion> findPublicByCategoryAndUserIdNotInOrderByRecommendationCount(ItemCategory category,
                                                                                    Collection<Long> userIds,
                                                                                    Pageable pageable);

    Page<ItemQuestion> findPublicBySubcategoryAndUserIdNotInOrderByRecommendationCount(ItemSubcategory subcategory,
                                                                                       Collection<Long> userIds,
                                                                                       Pageable pageable);

    Page<ItemQuestion> findPublicOrderByLikeCount(Pageable pageable);

    Page<ItemQuestion> findPublicByCategoryOrderByLikeCount(ItemCategory category, Pageable pageable);

    Page<ItemQuestion> findPublicBySubcategoryOrderByLikeCount(ItemSubcategory subcategory, Pageable pageable);

    Page<ItemQuestion> findPublicByUserIdNotInOrderByLikeCount(Collection<Long> userIds, Pageable pageable);

    Page<ItemQuestion> findPublicByCategoryAndUserIdNotInOrderByLikeCount(ItemCategory category,
                                                                          Collection<Long> userIds,
                                                                          Pageable pageable);

    Page<ItemQuestion> findPublicBySubcategoryAndUserIdNotInOrderByLikeCount(ItemSubcategory subcategory,
                                                                             Collection<Long> userIds,
                                                                             Pageable pageable);

    /** 이전 글: id가 더 작은 것 중 가장 큰 것 */
    Optional<ItemQuestion> findFirstByStatusAndIdLessThanOrderByIdDesc(ItemQuestionStatus status, Long id);

    /** 다음 글: id가 더 큰 것 중 가장 작은 것 */
    Optional<ItemQuestion> findFirstByStatusAndIdGreaterThanOrderByIdAsc(ItemQuestionStatus status, Long id);

    /** 작성자 id별 질문 글 수(숨긴 글 포함). 하나도 없는 회원은 결과에 없다 */
    List<CountByKey> countGroupByUserId(Collection<Long> userIds);

    /** 회원이 쓴 질문 글(숨긴 글 포함). 정렬은 pageable로 준다. 개수는 countGroupByUserId와 같은 조건이다 */
    Page<ItemQuestion> findByUserId(Long userId, Pageable pageable);

    /** 관리자 목록. 숨긴 글도 statuses에 넣으면 준다 */
    Page<ItemQuestion> findByStatusIn(Collection<ItemQuestionStatus> statuses, Pageable pageable);

    Page<ItemQuestion> findByStatusInAndCategory(Collection<ItemQuestionStatus> statuses, ItemCategory category,
                                                 Pageable pageable);

    Page<ItemQuestion> findByStatusInAndTitleContainingIgnoreCase(Collection<ItemQuestionStatus> statuses, String title,
                                                                  Pageable pageable);

    Page<ItemQuestion> findByStatusInAndCategoryAndTitleContainingIgnoreCase(Collection<ItemQuestionStatus> statuses,
                                                                             ItemCategory category, String title,
                                                                             Pageable pageable);

    /** 관리자 목록 중 고른 글만(신고 접수된 글). 숨긴 글도 준다 */
    Page<ItemQuestion> findByIdIn(Collection<Long> ids, Pageable pageable);

    Page<ItemQuestion> findByIdInAndCategory(Collection<Long> ids, ItemCategory category, Pageable pageable);

    Page<ItemQuestion> findByIdInAndTitleContainingIgnoreCase(Collection<Long> ids, String title, Pageable pageable);

    Page<ItemQuestion> findByIdInAndCategoryAndTitleContainingIgnoreCase(Collection<Long> ids, ItemCategory category,
                                                                         String title, Pageable pageable);

    /** 상태별 질문 글 수. 글이 없는 상태는 결과에 없다 */
    List<ItemQuestionStatusCount> countGroupByStatus();
}
