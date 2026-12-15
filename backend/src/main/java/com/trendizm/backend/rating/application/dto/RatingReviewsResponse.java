package com.trendizm.backend.rating.application.dto;

import java.time.LocalDateTime;

/**
 * GET /api/ratings/{ratingId}/reviews 응답. 서비스가 RatingReviewResponse로 만든 뒤 of로 옮긴다.
 * 후기 하나. warning은 작성자가 내용을 가릴 때 쓴 경고문이다(null이면 가리지 않음). 본문도 함께 주고, 가리는 건 화면이 한다.
 * mine은 보는 사람이 작성자인지, likedByMe는 보는 사람이 공감했는지, accusedByMe는 보는 사람이 이미 신고했는지다
 * (처리된 신고 포함, 로그인하지 않았으면 모두 false).
 * hiddenByAdmin은 관리자가 숨긴 후기인지다. 숨긴 후기는 목록에 없고 작성자의 내 후기 조회로만 나가므로, 화면이 수정 폼 대신 안내를 보일 때 쓴다.
 */
public record RatingReviewsResponse(
        Long id,
        Long contentId,
        SentimentResponse sentiment,
        int score,
        String title,
        String body,
        Integer progress,
        String warning,
        String authorNickname,
        boolean mine,
        long likeCount,
        boolean likedByMe,
        boolean accusedByMe,
        boolean hiddenByAdmin,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static RatingReviewsResponse of(RatingReviewResponse value) {
        return new RatingReviewsResponse(value.id(), value.contentId(), value.sentiment(), value.score(),
                value.title(), value.body(), value.progress(), value.warning(), value.authorNickname(), value.mine(),
                value.likeCount(), value.likedByMe(), value.accusedByMe(), value.hiddenByAdmin(), value.createdAt(),
                value.updatedAt());
    }

    /**
     * 후기 저장(POST /api/ratings/{ratingId}/reviews) 결과. created는 새로 만들었는지(false면 기존 후기를 수정),
     * rewardPoint는 이번에 적립한 포인트다. 보상은 후기마다 처음 작성할 때 한 번만 준다(수정하면 0).
     */
    public record Save(RatingReviewResponse review, boolean created, int rewardPoint) {
    }
}
