package com.trendizm.backend.member.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 이용 제한 사유. 관리자가 약관 조항을 기준으로 고르고, 이용이 제한된 회원에게 label을 보여 준다. 요청·응답에는 slug(예: "false_info")를 쓴다.
 * 신고 사유(accuse의 AccuseReason)와 비슷하지만 따로 바뀌는 목록이라 나눈다.
 * 운영 DB에 허용 값 CHECK가 생기므로 값을 추가하면 운영 DB도 직접 고쳐야 한다.
 */
public enum SanctionReason {

    /** 특정인 공격 */
    ABUSE("욕설·비방"),
    HATE("혐오·비하"),
    SEXUAL("선정적 게시물"),
    SPAM("광고·도배"),
    FALSE_INFO("허위 정보 유포"),
    PRIVACY("개인정보 노출"),
    IMPERSONATION("사칭"),
    COPYRIGHT("저작권 침해"),
    /** 신고 기능 악용 */
    REPORT_ABUSE("허위 신고 남용"),
    /** 기타. 구체적인 위반 내용(detail)이 필수다 */
    ETC("기타");

    private final String label;

    SanctionReason(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 구체적인 위반 내용을 반드시 적어야 하는 사유인지 */
    public boolean requiresDetail() {
        return this == ETC;
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<SanctionReason> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip();
        return Arrays.stream(values()).filter(reason -> reason.slug().equalsIgnoreCase(normalized)).findFirst();
    }
}
