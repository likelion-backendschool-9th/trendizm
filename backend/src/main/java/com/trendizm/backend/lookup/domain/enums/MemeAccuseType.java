package com.trendizm.backend.lookup.domain.enums;

import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 관리자 신고 목록·기각에서 고르는 밈 신고 대상 종류. 요청에는 slug(memes, interpretations, comments)로 받고,
 * accuse에는 그 엔티티의 테이블 이름 상수를 넘긴다. 브라우저가 보낸 문자열을 테이블 이름으로 그대로 쓰지 않으려고 둔다.
 * 대댓글은 댓글과 같은 테이블이라 comments에 들어간다.
 */
public enum MemeAccuseType {

    MEME("memes", Meme.TABLE_NAME),
    INTERPRETATION("interpretations", MemeInterpretation.TABLE_NAME),
    COMMENT("comments", MemeComment.TABLE_NAME);

    private final String slug;
    private final String tableName;

    MemeAccuseType(String slug, String tableName) {
        this.slug = slug;
        this.tableName = tableName;
    }

    public String slug() {
        return slug;
    }

    /** accuses.target에 저장된 값 */
    public String tableName() {
        return tableName;
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<MemeAccuseType> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(type -> type.slug.equals(normalized)).findFirst();
    }
}
