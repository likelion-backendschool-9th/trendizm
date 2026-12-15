package com.trendizm.backend.admin.application.dto;

/**
 * 회원 한 명의 활동 수. 회원 목록의 작성 글·댓글·평점과 같은 기준이다.
 * 작성 글 = memeOpinion + itemQuestion + itemRecommendation, 댓글 = memeComment + itemComment, 평점 = ratingReview
 */
public record AdminMemberActivitiesCountsResponse(
        long memeOpinion,
        long memeComment,
        long itemQuestion,
        long itemRecommendation,
        long itemComment,
        long ratingReview
) {
}
