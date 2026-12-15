package com.trendizm.backend.save.domain.enums;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;

/**
 * 저장할 수 있는 콘텐츠 종류 (ERD saves.target_content, varchar(30)).
 * slug는 API에서 쓰는 이름이다(내 저장 목록의 ?type=, 응답의 type).
 */
@Getter
public enum SaveTargetContent {

    /** 트렌드 아이템 질문 글 (item_questions) */
    ITEM_QUESTION("item", "트렌드 아이템"),
    /** 호불호 평점 콘텐츠 (rating_contents) */
    RATING_CONTENT("rating", "호불호 평점"),
    /** 밈 문서 (memes) */
    MEME("meme", "밈");

    private final String slug;
    private final String label;

    SaveTargetContent(String slug, String label) {
        this.slug = slug;
        this.label = label;
    }

    public static Optional<SaveTargetContent> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.slug.equals(slug)).findFirst();
    }
}
