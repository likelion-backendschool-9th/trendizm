package com.trendizm.backend.item.domain.enums;

import com.fasterxml.jackson.annotation.JsonAlias;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/**
 * 추천한 사람이 등록할 때 직접 고르는 광고 표시. 여러 개를 고를 수 있어 items.ad_disclosures(jsonb)에 이름 목록으로 저장한다.
 * 예: ["FREE_PRODUCT", "AFFILIATE"]. 요청·응답에는 slug(free-product, affiliate)를 쓴다.
 * 해당 없음은 혼자만 고른다(exclusive).
 * ADMIN_MARKED는 추천한 사람이 고르는 값이 아니라, 관리자가 광고로 표시할 때 고른 값 뒤에 붙인다. 예: ["NONE", "ADMIN_MARKED"]
 */
public enum ItemAdDisclosure {

    PAID_AD("유료 광고", false),
    FREE_PRODUCT("제품·서비스 무상 제공", false),
    DISCOUNT("할인·쿠폰 제공", false),
    AFFILIATE("제휴링크(수수료)", false),
    INSIDER("직원·관계자", false),
    /**
     * 대가를 받지 않음(직접 샀거나 찾아본 정보로 추천 등).
     * 예전에 따로 있던 SELF_PAID(직접 구매)로 저장된 아이템도 이 값으로 읽는다. DB에 SELF_PAID가 남아 있는 동안은 JsonAlias를 지우지 않는다
     */
    @JsonAlias("SELF_PAID")
    NONE("해당 없음", true),
    /** 관리자가 광고로 확인해 표시함. 등록할 때는 고를 수 없다 */
    ADMIN_MARKED("운영자 확인 광고", false);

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

    /** 추천한 사람이 등록할 때 고를 수 있는지 */
    public boolean isSelectable() {
        return this != ADMIN_MARKED;
    }

    /** 예: FREE_PRODUCT → free-product */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** slug로 찾는다. 예: "free-product" → FREE_PRODUCT. 없으면 빈 Optional */
    public static Optional<ItemAdDisclosure> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }

    /** 등록할 때 고를 수 있는 조합인지. 관리자 전용 값이 없고, 하나 이상이어야 하고, 하나만 고르는 항목은 혼자여야 한다. 같은 값이 여러 번 있으면 한 번으로 본다 */
    public static boolean isValidSelection(Collection<ItemAdDisclosure> selection) {
        if (!selection.stream().allMatch(ItemAdDisclosure::isSelectable)) {
            return false;
        }
        long count = selection.stream().distinct().count();
        return count == 1 || (count > 1 && selection.stream().noneMatch(ItemAdDisclosure::isExclusive));
    }
}
