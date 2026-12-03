package com.trendizm.backend.lookup.application.port;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 문서 목록의 출처 사이트 필터. 어느 주소가 어느 사이트인지는 저장소(JpaMemeRepository)가 정한다.
 * API에서는 slug(예: youtube)로 받는다.
 */
public enum MemeSite {
    /** 거르지 않는다 */
    ALL,
    YOUTUBE,
    INSTAGRAM,
    TIKTOK,
    THREADS,
    X,
    /** 위 사이트가 아닌 나머지 (블로그, 커뮤니티 등) */
    OTHER;

    /** 예: YOUTUBE → youtube */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** slug로 찾는다. 예: "youtube" → YOUTUBE. 없으면 빈 Optional */
    public static Optional<MemeSite> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
