package com.trendizm.backend.lookup.application.port;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 문서 목록의 출처 사이트 필터. 출처 주소의 도메인으로 고르고 하위 도메인도 포함한다(도메인은 frontend/lib/platform.ts와 맞춘다).
 * API에서는 slug(예: youtube)로 받는다.
 */
public enum MemeSite {
    /** 거르지 않는다 */
    ALL,
    YOUTUBE("youtube.com", "youtu.be"),
    INSTAGRAM("instagram.com"),
    TIKTOK("tiktok.com"),
    THREADS("threads.com", "threads.net"),
    X("x.com", "twitter.com"),
    /** 위 사이트가 아닌 나머지 (블로그, 커뮤니티 등) */
    OTHER;

    private final List<String> domains;

    MemeSite(String... domains) {
        this.domains = List.of(domains);
    }

    /** 이 사이트의 도메인. ALL과 OTHER는 비어 있다 */
    public List<String> getDomains() {
        return domains;
    }

    /** 이름이 있는 모든 사이트의 도메인. OTHER는 여기에 없는 도메인이다 */
    public static List<String> knownDomains() {
        return Arrays.stream(values()).flatMap(site -> site.domains.stream()).toList();
    }

    /** 예: YOUTUBE → youtube */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** slug로 찾는다. 예: "youtube" → YOUTUBE. 없으면 빈 Optional */
    public static Optional<MemeSite> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
