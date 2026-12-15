package com.trendizm.backend.item.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminStatsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminSummaryResponse;
import java.util.Collection;

/**
 * 관리자 트렌드 아이템 관리의 질문 글 조회. 관리자 API(admin 패키지)가 부른다.
 * 숨김·숨김 해제는 ItemService.changeQuestionVisibility
 */
public interface ItemAdminService {

    /**
     * 질문 글 목록(최신순, 숨긴 글 포함). status는 all, public(게시 중), hidden(숨김). 그 밖이면 ITEM_INVALID_STATUS_FILTER.
     * (accused(신고 접수)는 관리자 API가 getQuestionsIn으로 따로 처리해 여기로 오지 않는다)
     * category는 대분류 slug(예: fashion)이고 비우면 전체, 없는 slug면 ITEM_INVALID_CATEGORY.
     * keyword는 제목에서 대소문자 없이 찾고, 비우면 거르지 않는다
     */
    PageResponse<ItemQuestionAdminSummaryResponse> getQuestions(String status, String category, String keyword, int page,
                                                                int size);

    /**
     * ids 안의 질문 글만 담은 목록(최신순, 숨긴 글 포함). 관리자의 "신고 접수" 보기처럼 고를 글을 다른 도메인이 정할 때 쓴다.
     * ids가 비었으면 조회하지 않고 빈 페이지. category·keyword는 getQuestions와 같다
     */
    PageResponse<ItemQuestionAdminSummaryResponse> getQuestionsIn(Collection<Long> ids, String category, String keyword,
                                                                  int page, int size);

    ItemQuestionAdminStatsResponse getStats();
}
