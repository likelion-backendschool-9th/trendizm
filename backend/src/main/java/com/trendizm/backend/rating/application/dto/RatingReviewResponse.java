package com.trendizm.backend.rating.application.dto;

import com.trendizm.backend.rating.domain.entity.Rating;
import java.time.LocalDateTime;

/**
 * 후기 하나. warning은 작성자가 내용을 가릴 때 쓴 경고문이다(null이면 가리지 않음). 본문도 함께 주고, 가리는 건 화면이 한다.
 * mine은 보는 사람이 작성자인지, likedByMe는 보는 사람이 공감했는지, accusedByMe는 보는 사람이 이미 신고했는지다
 * (처리된 신고 포함, 로그인하지 않았으면 모두 false).
 * hiddenByAdmin은 관리자가 숨긴 후기인지다. 숨긴 후기는 목록에 없고 작성자의 내 후기 조회로만 나가므로, 화면이 수정 폼 대신 안내를 보일 때 쓴다.
 * 작성자 닉네임과 공감 정보는 서비스에서 채운다: from(rating).withAuthor(...).withMine(...).withLikes(...).withAccusedByMe(...)
 */
public record RatingReviewResponse(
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

    public static RatingReviewResponse from(Rating rating) {
        return new RatingReviewResponse(rating.getId(), rating.getContentId(), SentimentResponse.of(rating.getSentiment()),
                rating.getScore(), rating.getTitle(), rating.getBody(), rating.getProgress(), rating.getWarning(), null,
                false, 0, false, false, !rating.isPublic(),
                rating.getCreatedAt(), rating.getUpdatedAt());
    }

    public RatingReviewResponse withAuthor(String authorNickname) {
        return new RatingReviewResponse(id, contentId, sentiment, score, title, body, progress, warning, authorNickname,
                mine,
                likeCount, likedByMe, accusedByMe, hiddenByAdmin, createdAt, updatedAt);
    }

    public RatingReviewResponse withMine(boolean mine) {
        return new RatingReviewResponse(id, contentId, sentiment, score, title, body, progress, warning, authorNickname,
                mine,
                likeCount, likedByMe, accusedByMe, hiddenByAdmin, createdAt, updatedAt);
    }

    public RatingReviewResponse withLikes(long likeCount, boolean likedByMe) {
        return new RatingReviewResponse(id, contentId, sentiment, score, title, body, progress, warning, authorNickname,
                mine,
                likeCount, likedByMe, accusedByMe, hiddenByAdmin, createdAt, updatedAt);
    }

    public RatingReviewResponse withAccusedByMe(boolean accusedByMe) {
        return new RatingReviewResponse(id, contentId, sentiment, score, title, body, progress, warning, authorNickname,
                mine,
                likeCount, likedByMe, accusedByMe, hiddenByAdmin, createdAt, updatedAt);
    }
}
