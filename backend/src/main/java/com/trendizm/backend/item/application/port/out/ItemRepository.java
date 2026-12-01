package com.trendizm.backend.item.application.port.out;

import com.trendizm.backend.item.domain.entity.Item;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 추천 아이템(items) 저장소. 구현체는 adapter/out/persistence/JpaItemRepository (Spring Data가 자동 구현) */
public interface ItemRepository {

    Item save(Item item);

    Optional<Item> findById(Long id);

    List<Item> findByQuestionIdOrderByIdAsc(Long questionId);

    /** 관리자 신고 목록에 붙일 추천 아이템 */
    List<Item> findByIdIn(Collection<Long> ids);

    /**
     * 여러 질문 글의 추천 아이템 미리보기. 질문마다 "추천해요" 많은 순(같으면 먼저 등록한 순) 상위 limit개만,
     * 미리보기에 쓰는 칼럼만 DB에서 골라 온다. 결과는 질문 id, 순위 순서다
     */
    List<ItemPreviewRow> findTopPreviews(Collection<Long> questionIds, int limit);

    long countByQuestionId(Long questionId);

    /** 질문 id별 추천 아이템 수. 추천이 없는 질문은 결과에 없다 */
    List<CountByKey> countGroupByQuestionId(Collection<Long> questionIds);
}
