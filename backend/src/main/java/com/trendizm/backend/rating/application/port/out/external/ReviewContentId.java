package com.trendizm.backend.rating.application.port.out.external;

/** 후기 id와 그 후기가 속한 콘텐츠 id (RatingRepository.findReviewContentIds) */
public record ReviewContentId(Long reviewId, Long contentId) {
}
