package com.trendizm.backend.item.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminStats;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminSummary;

/**
 * 관리자 트렌드 아이템 관리의 질문 글 조회. 관리자 API(admin 패키지)가 부른다.
 * 숨김·숨김 해제는 ItemService.changeQuestionVisibility
 */
public interface ItemAdminService {

    /**
     * 질문 글 목록(최신순, 숨긴 글 포함). status는 all, public(게시 중), hidden(숨김). 그 밖이면 ITEM_INVALID_STATUS_FILTER.
     * category는 대분류 slug(예: fashion)이고 비우면 전체, 없는 slug면 ITEM_INVALID_CATEGORY.
     * keyword는 제목에서 대소문자 없이 찾고, 비우면 거르지 않는다
     */
    PageResponse<ItemQuestionAdminSummary> getQuestions(String status, String category, String keyword, int page,
                                                        int size);

    ItemQuestionAdminStats getStats();
}
