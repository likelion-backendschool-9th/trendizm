package com.trendizm.backend.lookup.application.port;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 의견 목록 정렬. in 포트가 domain을 참조하지 않도록 application.port에 둔다.
 * API에서는 slug(예: latest)로 받는다.
 */
public enum MemeInterpretationSort {
    /** 신뢰도순 (찬성 - 반대가 큰 순, 같으면 최신순) */
    TRUST,
    /** 최신순 */
    LATEST;

    /** 예: LATEST → latest */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** slug로 찾는다. 예: "latest" → LATEST. 없으면 빈 Optional */
    public static Optional<MemeInterpretationSort> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
