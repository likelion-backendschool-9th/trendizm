package com.trendizm.backend.item.application.port;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 질문 글 목록 정렬. in 포트가 domain을 참조하지 않도록 application.port에 둔다.
 * 추천 수·좋아요 수가 같으면 최신 글(id가 큰 글)이 먼저 온다. API에서는 slug(예: likes)로 받는다.
 */
public enum ItemQuestionSort {
    /** 최신순 (id 내림차순). 주소를 비우면 이 값이다 */
    LATEST,
    /** 오래된 순 (id 오름차순) */
    OLDEST,
    /** 공개 추천 아이템이 많은 순 */
    RECOMMENDATIONS,
    /** 좋아요가 많은 순 */
    LIKES;

    /** 예: LATEST → latest */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** slug로 찾는다. 예: "likes" → LIKES. 없으면 빈 Optional */
    public static Optional<ItemQuestionSort> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
