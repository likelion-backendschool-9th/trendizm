package com.trendizm.backend.rating.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 호불호 평점 관리의 콘텐츠 하나. 숨긴 콘텐츠도 준다.
 * - category: 대분류 slug(예: media), categoryLabel·subcategoryLabel: 화면 이름
 * - statusLabel: 진행 상태 화면 이름(예: 방영중)
 * - visibility: public(공개), hidden(관리자 숨김)
 * - likeCount·dislikeCount: 공개 후기 중 좋아요·싫어요 수. 사용자 화면의 수와 같다. 둘을 더하면 참여자(후기) 수다
 * - createdAt: 콘텐츠를 등록한 시각
 */
public record RatingContentAdminSummaryResponse(
        Long id,
        String title,
        String category,
        String categoryLabel,
        String subcategoryLabel,
        String statusLabel,
        String visibility,
        long likeCount,
        long dislikeCount,
        LocalDateTime createdAt
) {
}
