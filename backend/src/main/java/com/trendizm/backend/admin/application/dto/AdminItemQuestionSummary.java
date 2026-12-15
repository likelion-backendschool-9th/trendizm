package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.item.application.dto.ItemQuestionAdminSummary;
import java.time.LocalDateTime;

/**
 * 관리자 트렌드 아이템 관리의 질문 글 하나. item의 ItemQuestionAdminSummary에 작성자 닉네임과 처리 대기 신고 수를 붙인다.
 * - authorNickname: 탈퇴했거나 없는 회원이면 "탈퇴한 회원"
 * - openAccuseCount: 처리 대기 중인 신고 수. 처리된 신고는 세지 않는다
 */
public record AdminItemQuestionSummary(
        Long id,
        String title,
        String contentPreview,
        String category,
        String categoryLabel,
        String subcategoryLabel,
        String status,
        String authorNickname,
        long openAccuseCount,
        long recommendationCount,
        long commentCount,
        int viewCount,
        LocalDateTime createdAt
) {
    public static AdminItemQuestionSummary of(ItemQuestionAdminSummary question, String authorNickname,
                                              long openAccuseCount) {
        return new AdminItemQuestionSummary(question.id(), question.title(), question.contentPreview(),
                question.category(), question.categoryLabel(), question.subcategoryLabel(), question.status(),
                authorNickname, openAccuseCount, question.recommendationCount(), question.commentCount(),
                question.viewCount(), question.createdAt());
    }
}
