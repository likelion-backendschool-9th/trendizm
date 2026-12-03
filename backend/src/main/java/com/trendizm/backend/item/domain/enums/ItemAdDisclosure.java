package com.trendizm.backend.item.domain.enums;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/**
 * 추천한 사람이 등록할 때 직접 고르는 광고 표시. 여러 개를 고를 수 있어 items.ad_disclosures(jsonb)에 이름 목록으로 저장한다.
 * 예: ["FREE_PRODUCT", "AFFILIATE"]. 요청·응답에는 slug(free-product, affiliate)를 쓴다.
 * 직접 구매와 해당 없음은 하나만 고른다(exclusive)
 */
public enum ItemAdDisclosure {

    PAID_AD("유료 광고", false),
    FREE_PRODUCT("제품·서비스 무상 제공", false),
    DISCOUNT("할인·쿠폰 제공", false),
    AFFILIATE("제휴링크(수수료)", false),
    INSIDER("직원·관계자", false),
    SELF_PAID("직접 구매", true),
    /** 대가도 없고 직접 사지도 않음(찾아본 정보로 추천 등) */
    NONE("해당 없음", true);

    private final String label;
    private final boolean exclusive;

    ItemAdDisclosure(String label, boolean exclusive) {
        this.label = label;
        this.exclusive = exclusive;
    }

    public String getLabel() {
        return label;
    }

    /** 다른 항목과 함께 고를 수 없는지 */
    public boolean isExclusive() {
        return exclusive;
    }

    /** 예: SELF_PAID → self-paid */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** slug로 찾는다. 예: "self-paid" → SELF_PAID. 없으면 빈 Optional */
    public static Optional<ItemAdDisclosure> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }

    /** 함께 고를 수 있는지. 하나 이상이어야 하고, 하나만 고르는 항목은 혼자여야 한다. 같은 값이 여러 번 있으면 한 번으로 본다 */
    public static boolean isValidSelection(Collection<ItemAdDisclosure> selection) {
        long count = selection.stream().distinct().count();
        return count == 1 || (count > 1 && selection.stream().noneMatch(ItemAdDisclosure::isExclusive));
    }
}
