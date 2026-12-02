package com.trendizm.backend.item.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 추천한 사람이 등록할 때 직접 고르는 광고 표시 (ERD items.ad_disclosure, varchar(30)). 요청·응답에는 slug(ad, self-paid, none)를 쓴다.
 * 운영 DB에 허용 값 CHECK가 생기므로 값을 추가하면 운영 DB도 직접 고쳐야 한다
 */
public enum ItemAdDisclosure {

    /** 돈이나 제품을 받고 추천함 */
    AD("광고·협찬"),
    /** 직접 돈을 내고 사서 추천함 */
    SELF_PAID("내돈내산"),
    /** 둘 다 아님(선물받음, 써 보지 않음 등). 이 칸이 생기기 전에 등록한 아이템도 이 값이다 */
    NONE("해당 없음");

    private final String label;

    ItemAdDisclosure(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 예: SELF_PAID → self-paid */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** slug로 찾는다. 예: "self-paid" → SELF_PAID. 없으면 빈 Optional */
    public static Optional<ItemAdDisclosure> fromSlug(String slug) {
        return Arrays.stream(values()).filter(value -> value.getSlug().equals(slug)).findFirst();
    }
}
