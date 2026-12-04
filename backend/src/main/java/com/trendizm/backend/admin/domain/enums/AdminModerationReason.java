package com.trendizm.backend.admin.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 관리자가 숨기거나 지울 때 고르는 사유. 모든 대상 종류가 같은 값을 쓴다. 요청에는 slug(예: "false_info")로 받는다.
 * 신고 사유(accuse의 AccuseReason), 밈 처리 사유(lookup의 ModerationReason)와 같은 값이어야 한다. admin은 다른 도메인의 enum을
 * 참조할 수 없어 같은 값을 적어 두고, 같은지는 AdminModerationReasonTest가 검사한다.
 * label은 작성자에게 보내는 알림에 쓰는 화면 이름이다(아이템·평점). 밈은 lookup의 ModerationReason이 같은 이름을 쓴다.
 */
public enum AdminModerationReason {

    SEXUAL("선정적"),
    HATE("혐오·비하"),
    AD("광고"),
    FALSE_INFO("허위 정보"),
    ETC("기타");

    private final String label;

    AdminModerationReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<AdminModerationReason> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip();
        return Arrays.stream(values()).filter(reason -> reason.slug().equalsIgnoreCase(normalized)).findFirst();
    }
}
