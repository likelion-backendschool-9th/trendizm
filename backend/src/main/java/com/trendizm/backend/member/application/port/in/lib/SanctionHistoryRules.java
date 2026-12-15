package com.trendizm.backend.member.application.port.in.lib;

import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.domain.entity.MemberSanction;
import com.trendizm.backend.member.domain.enums.SanctionReason;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 회원 제재 이력(GET /api/admin/members/{memberId}/sanctions) 응답을 만드는 규칙.
 * 위반 수는 잘못 제한해서 취소한 것을 빼고 세고, 최근 위반 수와 사유별 권장 기간은 최근 1년(SanctionReason.RECENT) 안에 시작된 제재로 정한다.
 * 응답이 제재 여러 개와 지금 시각으로 만들어져 from(entity)로 만들 수 없어서 여기 둔다.
 */
public final class SanctionHistoryRules {

    private SanctionHistoryRules() {
    }

    /** sanctions는 최근 것부터 */
    public static AdminMemberSanctionsResponse toResponse(List<MemberSanction> sanctions, LocalDateTime now) {
        LocalDateTime since = now.minus(SanctionReason.RECENT);
        List<MemberSanction> recent = sanctions.stream()
                .filter(sanction -> sanction.isViolation() && !sanction.getStartedAt().isBefore(since))
                .toList();
        List<AdminMemberSanctionsResponse.ReasonCount> reasons = Arrays.stream(SanctionReason.values())
                .map(reason -> {
                    int count = (int) recent.stream().filter(sanction -> sanction.getReason() == reason).count();
                    return new AdminMemberSanctionsResponse.ReasonCount(reason.slug(), reason.getLabel(),
                            reason.isSevere(), count, reason.recommendedPeriod(count).slug());
                })
                .toList();
        return new AdminMemberSanctionsResponse(
                (int) sanctions.stream().filter(MemberSanction::isViolation).count(),
                recent.size(),
                reasons,
                sanctions.stream().map(sanction -> toEntry(sanction, now)).toList());
    }

    private static AdminMemberSanctionsResponse.Entry toEntry(MemberSanction sanction, LocalDateTime now) {
        boolean released = sanction.getReleaseType() != null;
        return new AdminMemberSanctionsResponse.Entry(sanction.getId(), sanction.getReason().slug(),
                sanction.getReason().getLabel(), sanction.getDetail(), sanction.getStartedAt(), sanction.getEndsAt(),
                sanction.isActive(now), sanction.getReleasedAt(),
                released ? sanction.getReleaseType().slug() : null,
                released ? sanction.getReleaseType().getLabel() : null);
    }
}
