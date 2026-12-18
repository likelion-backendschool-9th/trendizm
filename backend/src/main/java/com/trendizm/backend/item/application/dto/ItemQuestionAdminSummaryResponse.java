package com.trendizm.backend.item.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 트렌드 아이템 관리의 질문 글 하나. 숨긴 글도 준다.
 * - category: 대분류 slug(예: fashion), categoryLabel·subcategoryLabel: 화면 이름
 * - status: public(게시 중), hidden(숨김)
 * - contentPreview: 본문 앞부분(PREVIEW_LENGTH자, 넘으면 …)
 * - recommendationCount: 공개 추천 아이템 수, commentCount: 지우지 않은 댓글 수(대댓글 포함, 아이템 댓글도 모두).
 *   사용자 화면은 보는 사람이 볼 수 있는 댓글만 센다
 */
public record ItemQuestionAdminSummaryResponse(
        Long id,
        Long userId,
        String title,
        String contentPreview,
        String category,
        String categoryLabel,
        String subcategoryLabel,
        String status,
        long recommendationCount,
        long commentCount,
        int viewCount,
        LocalDateTime createdAt
) {
    public static final int PREVIEW_LENGTH = 200;
}
