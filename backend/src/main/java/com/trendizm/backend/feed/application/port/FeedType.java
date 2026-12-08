package com.trendizm.backend.feed.application.port;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 피드 목록에서 고르는 영상 형식(GET /api/feeds?type=). 피드의 형식(domain/enums/FeedFormat)과 이름이 같다.
 * in 포트가 domain을 참조하지 않도록 application.port에 둔다. API에서는 slug(long, short)로 받는다.
 */
public enum FeedType {
    /** 롱폼 (FeedFormat.LONG) */
    LONG,
    /** 숏폼 (FeedFormat.SHORT) */
    SHORT;

    /** 예: LONG → long */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** slug로 찾는다. 예: "short" → SHORT. 없으면 빈 Optional */
    public static Optional<FeedType> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
