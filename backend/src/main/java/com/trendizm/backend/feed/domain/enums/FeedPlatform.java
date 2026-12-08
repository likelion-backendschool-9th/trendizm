package com.trendizm.backend.feed.domain.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * 피드 영상의 플랫폼 (feeds.platform). 상수 이름이 그대로 DB 값과 피드 수집 파이프라인(python/feed/feed_pipeline.py)의
 * platform 값이다. 순위의 Platform(ranking)과 같은 소문자 slug를 쓴다. Threads는 영상 피드로 모으지 않아서 없다.
 * 임베드 주소는 저장하지 않고 platform과 externalId로 만든다(ERD feeds note).
 */
public enum FeedPlatform {

    youtube("YouTube"),
    instagram("Instagram"),
    x("X"),
    tiktok("TikTok");

    private final String label;

    FeedPlatform(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** slug(상수 이름)로 찾는다. 없으면 empty */
    public static Optional<FeedPlatform> fromSlug(String slug) {
        return Arrays.stream(values()).filter(platform -> platform.name().equals(slug)).findFirst();
    }
}
