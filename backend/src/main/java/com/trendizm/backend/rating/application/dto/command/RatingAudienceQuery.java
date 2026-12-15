package com.trendizm.backend.rating.application.dto.command;

import com.trendizm.backend.rating.domain.enums.Sentiment;

/** 공통 특성 TOP5 조회. 콘텐츠와 좋아요·싫어요 중 어느 쪽인지 */
public record RatingAudienceQuery(Long contentId, Sentiment sentiment) {
}
