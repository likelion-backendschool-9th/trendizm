package com.trendizm.backend.accuse.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 관리자가 신고를 닫은 처리 (ERD accuses.close_action, varchar(30)). 신고를 닫을 때 그 대상에 한 처리를 남긴다.
 * 다른 도메인은 이 enum을 참조할 수 없어 slug(예: "hidden")로 넘긴다.
 * 값을 추가하면 운영 DB의 accuses_close_action_check 제약도 함께 고친다.
 * actioned는 회원이 받은 신고에서 "조치된 신고"로 셀지다. 관리자가 그 회원의 글을 위반으로 보고 직접 처리한 것만 넣는다.
 */
public enum AccuseCloseAction {

    /** 대상은 그대로 두고 신고만 닫음 */
    DISMISSED("기각", false),
    HIDDEN("숨김", true),
    /**
     * 밈 단어 경고. 단어가 민감하다는 표시라 조치에 넣지 않는다.
     * 같은 단어의 문서 전부에 한꺼번에 걸리므로, 넣으면 그 단어로 문서를 만든 회원 모두의 조치 수가 늘어난다
     */
    WARNED("경고", false),
    /** 댓글 삭제 */
    DELETED("삭제", true),
    /** 추천 아이템을 운영자 확인 광고로 표시. 뒷광고를 잡아낸 것이라 조치와 따로 센다(받은 신고 요약의 adMarked) */
    AD_MARKED("광고 표시", false),
    /**
     * 신고 누적 자동 숨김(#210). 관리자가 판단한 것이 아니라 신고 수로 숨긴 것이라 조치에 넣지 않는다.
     * 관리자가 위반으로 확정하면 HIDDEN으로 바뀌어 조치에 들어간다. 잘못 숨겨졌으면 숨김을 푼다
     */
    AUTO_HIDDEN("자동 숨김", false);

    private final String label;
    private final boolean actioned;

    AccuseCloseAction(String label, boolean actioned) {
        this.label = label;
        this.actioned = actioned;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActioned() {
        return actioned;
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
