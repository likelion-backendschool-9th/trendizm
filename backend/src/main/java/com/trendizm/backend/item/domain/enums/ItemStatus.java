package com.trendizm.backend.item.domain.enums;

/**
 * 추천 아이템 노출 상태 (ERD items.status, varchar(30)). 일반 조회는 PUBLIC만 보여 준다.
 * 운영 DB에 허용 값 CHECK가 생기므로 값을 추가하면 운영 DB도 직접 고쳐야 한다
 */
public enum ItemStatus {

    PUBLIC("공개"),
    HIDDEN("숨김");

    private final String label;

    ItemStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
