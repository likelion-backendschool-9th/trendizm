package com.trendizm.backend.item.application.dto.command;

import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;

/**
 * 질문 글 목록 조건. category·subcategory는 비어 있으면 전체다.
 * 둘 다 있으면 소분류가 그 대분류에 속해야 한다(아니면 ITEM_CATEGORY_MISMATCH).
 * viewerId가 있으면 그 회원이 차단한 회원의 글은 빠진다. 비로그인이면 null.
 */
public record ItemQuestionQuery(ItemCategory category, ItemSubcategory subcategory, int page, int size, Long viewerId) {

    /** 보는 사람 없이(비로그인 기준) 조회한다 */
    public ItemQuestionQuery(ItemCategory category, ItemSubcategory subcategory, int page, int size) {
        this(category, subcategory, page, size, null);
    }
}
