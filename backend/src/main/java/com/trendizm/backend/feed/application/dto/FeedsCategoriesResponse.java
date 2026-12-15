package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.enums.FeedPlatform;

/**
 * 피드 플랫폼 하나(GET /api/feeds/categories).
 * slug는 피드 응답(FeedResponse)의 platform 값(예: youtube), label은 화면에 보여 줄 이름(예: YouTube)이다.
 */
public record FeedsCategoriesResponse(String slug, String label) {

    public static FeedsCategoriesResponse of(FeedPlatform platform) {
        return new FeedsCategoriesResponse(platform.name(), platform.getLabel());
    }
}
