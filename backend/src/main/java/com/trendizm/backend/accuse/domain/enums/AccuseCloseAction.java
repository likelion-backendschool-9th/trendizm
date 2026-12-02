package com.trendizm.backend.accuse.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 관리자가 신고를 닫은 처리 (ERD accuses.close_action, varchar(30)). 신고를 닫을 때 그 대상에 한 처리를 남긴다.
 * 다른 도메인은 이 enum을 참조할 수 없어 slug(예: "hidden")로 넘긴다.
 * 값을 추가하면 운영 DB의 accuses_close_action_check 제약도 함께 고친다.
 */
public enum AccuseCloseAction {

    /** 대상은 그대로 두고 신고만 닫음 */
    DISMISSED("기각"),
    HIDDEN("숨김"),
    /** 밈 단어 경고 */
    WARNED("경고"),
    /** 댓글 삭제 */
    DELETED("삭제"),
    /** 추천 아이템을 운영자 확인 광고로 표시. 아직 쓰는 곳이 없다(기능을 만들 때 쓴다) */
    AD_MARKED("광고 표시");

    private final String label;

    AccuseCloseAction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<AccuseCloseAction> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip();
        return Arrays.stream(values()).filter(action -> action.slug().equalsIgnoreCase(normalized)).findFirst();
    }
}
