package com.trendizm.backend.admin.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** 관리자 회원 활동 목록의 종류. 요청에는 slug로 받는다 */
public enum MemberActivityKind {

    MEME_OPINION("meme-opinion"),
    MEME_COMMENT("meme-comment"),
    ITEM_QUESTION("item-question"),
    ITEM_RECOMMENDATION("item-recommendation"),
    ITEM_COMMENT("item-comment"),
    RATING_REVIEW("rating-review");

    private final String slug;

    MemberActivityKind(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<MemberActivityKind> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(kind -> kind.slug.equals(normalized)).findFirst();
    }
}
