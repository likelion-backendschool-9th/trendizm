package com.trendizm.backend.member.domain.enums;

import java.time.Period;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 이용 제한 사유. 관리자가 약관 조항을 기준으로 고르고, 이용이 제한된 회원에게 label을 보여 준다. 요청·응답에는 slug(예: "false_info")를 쓴다.
 * 신고 사유(accuse의 AccuseReason)와 비슷하지만 따로 바뀌는 목록이라 나눈다.
 * 운영 DB에 허용 값 CHECK가 생기므로 값을 추가하면 운영 DB도 직접 고쳐야 한다.
 * <p>
 * 권장 기간(#186): 같은 사유로 최근 1년(RECENT) 안에 위반한 횟수에 따라 이번 제재의 기간을 권장한다. 관리자는 바꿀 수 있다.
 * 일반 사유는 1일 → 3일 → 7일 → 30일 → 영구, 한 번으로도 피해가 큰 중대 사유(severe)는 7일 → 30일 → 영구다.
 */
public enum SanctionReason {

    /** 특정인 공격 */
    ABUSE("욕설·비방", false),
    HATE("혐오·비하", false),
    SEXUAL("선정적 게시물", true),
    SPAM("광고·도배", false),
    FALSE_INFO("허위 정보 유포", false),
    PRIVACY("개인정보 노출", true),
    IMPERSONATION("사칭", true),
    COPYRIGHT("저작권 침해", false),
    /** 신고 기능 악용 */
    REPORT_ABUSE("허위 신고 남용", false),
    /** 기타. 구체적인 위반 내용(detail)이 필수다 */
    ETC("기타", false);

    /** 위반 횟수를 세는 기간. 이보다 오래된 제재는 권장 기간을 정할 때 세지 않는다(이력에는 남는다) */
    public static final Period RECENT = Period.ofYears(1);

    private static final List<SanctionPeriod> GENERAL_STEPS = List.of(
            SanctionPeriod.DAY_1, SanctionPeriod.DAY_3, SanctionPeriod.DAY_7, SanctionPeriod.DAY_30, SanctionPeriod.PERMANENT);
    private static final List<SanctionPeriod> SEVERE_STEPS = List.of(
            SanctionPeriod.DAY_7, SanctionPeriod.DAY_30, SanctionPeriod.PERMANENT);

    private final String label;
    /** 한 번으로도 피해가 큰 사유. 권장 기간이 더 무거운 단계부터 시작한다 */
    private final boolean severe;

    SanctionReason(String label, boolean severe) {
        this.label = label;
        this.severe = severe;
    }

    public boolean isSevere() {
        return severe;
    }

    /**
     * 같은 사유로 최근 1년 안에 previousCount번 위반한 회원에게 이번 제재로 권장하는 기간.
     * 단계를 넘으면 마지막 단계(영구)다. 예: 일반 사유 0번 → 1일, 2번 → 7일, 4번 이상 → 영구
     */
    public SanctionPeriod recommendedPeriod(int previousCount) {
        List<SanctionPeriod> steps = severe ? SEVERE_STEPS : GENERAL_STEPS;
        return steps.get(Math.min(Math.max(previousCount, 0), steps.size() - 1));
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
