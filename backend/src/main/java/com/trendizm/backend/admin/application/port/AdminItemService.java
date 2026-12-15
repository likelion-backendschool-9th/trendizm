package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminItemsQuestionsResponse;
import com.trendizm.backend.admin.application.dto.AdminItemsStatsResponse;
import com.trendizm.backend.global.response.PageResponse;

/** 관리자 트렌드 아이템 관리. 질문 글 숨김·해제는 AdminModerationService(item-questions) */
public interface AdminItemService {

    /**
     * 질문 글 목록(최신순, 숨긴 글 포함). 인자는 ItemAdminService.getQuestions와 같고,
     * status에 accused(처리 대기 신고가 있는 글만)를 더 받는다
     */
    PageResponse<AdminItemsQuestionsResponse> getQuestions(String status, String category, String keyword, int page,
                                                           int size);

    AdminItemsStatsResponse getStats();
}
