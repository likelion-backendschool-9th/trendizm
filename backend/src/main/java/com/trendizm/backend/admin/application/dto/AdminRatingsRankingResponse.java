package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.rating.application.dto.RatingContentAdminSummaryResponse;
import java.time.LocalDateTime;

/**
 * GET /api/admin/ratings/ranking 응답. 콘텐츠 목록(GET /api/admin/ratings/contents)의 한 줄과 같은 모양이다.
 * 관리자 호불호 평점 관리의 콘텐츠 하나. rating의 RatingContentAdminSummaryResponse에 처리 대기 신고 수를 붙인다.
 * - visibility: public(공개), hidden(숨김)
 * - participantCount: 좋아요 + 싫어요(공개 후기 수)
 * - openAccuseCount: 이 콘텐츠의 후기에 걸린 처리 대기 신고 수. 콘텐츠 자체는 신고 대상이 아니다
 * - createdAt: 콘텐츠를 등록한 시각(관리자 대시보드의 최근 목록에 쓴다)
 */
public record AdminRatingsRankingResponse(
        Long id,
        String title,
        String category,
        String categoryLabel,
        String subcategoryLabel,
        String statusLabel,
        String visibility,
        long likeCount,
        long dislikeCount,
        long participantCount,
        long openAccuseCount,
        LocalDateTime createdAt
) {
    public static AdminRatingsRankingResponse of(RatingContentAdminSummaryResponse content, long openAccuseCount) {
        return new AdminRatingsRankingResponse(content.id(), content.title(), content.category(),
                content.categoryLabel(), content.subcategoryLabel(), content.statusLabel(), content.visibility(),
                content.likeCount(), content.dislikeCount(), content.likeCount() + content.dislikeCount(),
                openAccuseCount, content.createdAt());
    }
}
