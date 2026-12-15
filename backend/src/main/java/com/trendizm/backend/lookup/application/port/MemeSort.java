package com.trendizm.backend.lookup.application.port;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 문서 목록 정렬. in 포트가 domain을 참조하지 않도록 application.port에 둔다.
 * API에서는 slug(예: opinions)로 받는다.
 */
public enum MemeSort {
    /** 최근 등록순 */
    LATEST,
    /** 공개 의견이 많은 순 (같으면 최근 등록순) */
    OPINIONS;

    /** 예: OPINIONS → opinions */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** slug로 찾는다. 예: "opinions" → OPINIONS. 없으면 빈 Optional */
    public static Optional<MemeSort> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
