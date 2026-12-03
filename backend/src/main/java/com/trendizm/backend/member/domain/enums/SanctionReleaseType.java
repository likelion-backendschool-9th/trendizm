package com.trendizm.backend.member.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 이용 제한을 일찍 푼 이유. 요청·응답에는 slug(early, canceled)를 쓴다.
 * 운영 DB에 허용 값 CHECK가 생기므로 값을 추가하면 운영 DB도 직접 고쳐야 한다.
 */
public enum SanctionReleaseType {

    /** 위반은 맞지만 일찍 풀어 준다. 위반 횟수에 넣는다 */
    EARLY("감경"),
    /** 잘못 제한했다. 이력에는 남기고 위반 횟수에서 뺀다 */
    CANCELED("오처분 취소");

    private final String label;

    SanctionReleaseType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<SanctionReleaseType> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip();
        return Arrays.stream(values()).filter(type -> type.slug().equalsIgnoreCase(normalized)).findFirst();
    }
}
