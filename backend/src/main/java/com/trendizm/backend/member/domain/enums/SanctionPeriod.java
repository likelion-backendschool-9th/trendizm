package com.trendizm.backend.member.domain.enums;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Optional;

/**
 * 관리자가 고르는 이용 제한 기간. 요청에서만 쓰고 저장하지 않는다(끝나는 시각만 member_sanctions.ends_at에 저장).
 * 선택지가 바뀌어도 테이블은 그대로다.
 */
public enum SanctionPeriod {

    DAY_1("1d", 1),
    DAY_3("3d", 3),
    DAY_7("7d", 7),
    /** 한 달은 30일로 고정한다 */
    DAY_30("30d", 30),
    PERMANENT("permanent", null);

    private final String slug;
    private final Integer days;

    SanctionPeriod(String slug, Integer days) {
        this.slug = slug;
        this.days = days;
    }

    public String slug() {
        return slug;
    }

    /**
     * 제한이 끝나는 시각. 영구면 null.
     * 회원에게 분까지만 보여 주므로 초를 버린다. 남겨 두면 안내한 시각이 됐는데도 잠깐 로그인할 수 없다
     */
    public LocalDateTime endsAt(LocalDateTime startedAt) {
        return days == null ? null : startedAt.plusDays(days).truncatedTo(ChronoUnit.MINUTES);
    }

    /** 대소문자·앞뒤 공백은 무시한다. 없는 값이면 empty */
    public static Optional<SanctionPeriod> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip();
        return Arrays.stream(values()).filter(period -> period.slug.equalsIgnoreCase(normalized)).findFirst();
    }
}
