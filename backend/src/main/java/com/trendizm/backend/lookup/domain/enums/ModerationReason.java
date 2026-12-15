package com.trendizm.backend.lookup.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 관리자가 문서·의견을 숨기거나 댓글을 지울 때 고르는 사유. 작성자에게 보낼 알림에 쓴다(DB에는 저장하지 않는다).
 * 관리자·작성자가 헷갈리지 않게 신고 사유(accuse의 AccuseReason)와 같은 값을 쓴다. 요청에는 slug로 받는다.
 */
public enum ModerationReason {

    SEXUAL("선정적"),
    HATE("혐오·비하"),
    AD("광고"),
    FALSE_INFO("허위 정보"),
    ETC("기타"),
    /** 신고 누적 자동 숨김(#210) 전용. 관리자 숨김 사유(admin의 AdminModerationReason)와 같은 값 */
    ACCUSE_PILE("신고 누적");

    private final String label;

    ModerationReason(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<ModerationReason> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip();
        return Arrays.stream(values()).filter(reason -> reason.slug().equalsIgnoreCase(normalized)).findFirst();
    }
}
