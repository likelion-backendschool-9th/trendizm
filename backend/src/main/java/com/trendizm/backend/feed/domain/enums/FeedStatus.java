package com.trendizm.backend.feed.domain.enums;

/** 피드 공개 상태 (feeds.status). 관리자가 숨길 수 있다. 일반 조회에서는 PUBLIC만 보여 준다 */
public enum FeedStatus {

    PUBLIC("공개"),
    HIDDEN("숨김");

    private final String label;

    FeedStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
