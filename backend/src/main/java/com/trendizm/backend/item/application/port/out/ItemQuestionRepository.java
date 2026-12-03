package com.trendizm.backend.item.application.port.out;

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

    /** 관리자 신고 목록에 붙일 질문 글. 숨긴 글도 준다 */
    List<ItemQuestion> findByIdIn(Collection<Long> ids);

    Page<ItemQuestion> findByStatus(ItemQuestionStatus status, Pageable pageable);

    Page<ItemQuestion> findByStatusAndCategory(ItemQuestionStatus status, ItemCategory category, Pageable pageable);

    Page<ItemQuestion> findByStatusAndSubcategory(ItemQuestionStatus status, ItemSubcategory subcategory,
                                                  Pageable pageable);

    /** 이전 글: id가 더 작은 것 중 가장 큰 것 */
    Optional<ItemQuestion> findFirstByStatusAndIdLessThanOrderByIdDesc(ItemQuestionStatus status, Long id);

    /** 다음 글: id가 더 큰 것 중 가장 작은 것 */
    Optional<ItemQuestion> findFirstByStatusAndIdGreaterThanOrderByIdAsc(ItemQuestionStatus status, Long id);

    /** 작성자 id별 질문 글 수(숨긴 글 포함). 하나도 없는 회원은 결과에 없다 */
    List<CountByKey> countGroupByUserId(Collection<Long> userIds);
}
