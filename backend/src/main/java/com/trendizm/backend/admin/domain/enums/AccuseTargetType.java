package com.trendizm.backend.admin.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 관리자 신고 내역의 대상 종류. 요청에는 slug(예: "meme-comments")로 받고, accuse에는 그 엔티티의 테이블 이름을 넘긴다.
 * 브라우저가 보낸 문자열을 테이블 이름으로 그대로 쓰지 않으려고 둔다.
 * 테이블 이름은 다른 도메인 엔티티의 TABLE_NAME 상수와 같아야 한다. admin은 다른 도메인 엔티티를 참조할 수 없어 같은 값을 적어 두고,
 * 같은지는 AccuseTargetTypeTest가 검사한다.
 * tab은 화면의 탭(게시물 post, 댓글 comment)이다.
 */
public enum AccuseTargetType {

    MEME("memes", "memes", "post", "밈 문서"),
    MEME_INTERPRETATION("meme-interpretations", "meme_interpretations", "post", "밈 의견"),
    MEME_COMMENT("meme-comments", "meme_comments", "comment", "밈 댓글"),
    ITEM_QUESTION("item-questions", "item_questions", "post", "질문 글"),
    ITEM_RECOMMENDATION("item-recommendations", "items", "post", "추천 아이템"),
    ITEM_COMMENT("item-comments", "item_comments", "comment", "아이템 댓글"),
    RATING_REVIEW("rating-reviews", "ratings", "post", "평점 후기");

    private final String slug;
    private final String tableName;
    private final String tab;
    private final String label;

    AccuseTargetType(String slug, String tableName, String tab, String label) {
        this.slug = slug;
        this.tableName = tableName;
        this.tab = tab;
        this.label = label;
    }

    public String slug() {
        return slug;
    }

    /** accuses.target에 저장된 값 */
    public String tableName() {
        return tableName;
    }

    public String tab() {
        return tab;
    }

    public String getLabel() {
        return label;
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<AccuseTargetType> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(type -> type.slug.equals(normalized)).findFirst();
    }

    /** accuses.target 값으로 찾는다. 없으면 empty */
    public static Optional<AccuseTargetType> fromTableName(String tableName) {
        return Arrays.stream(values()).filter(type -> type.tableName.equals(tableName)).findFirst();
    }
}
