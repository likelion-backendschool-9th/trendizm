package com.trendizm.backend.member.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 회원의 제재 이력(최근 것부터). violationCount는 잘못 제한해서 취소한 것을 뺀 수(기간 제한 없이 전부).
 * recentViolationCount는 그중 최근 1년(SanctionReason.RECENT) 안에 시작된 수다. 권장 기간은 사유별로 정하므로,
 * 여러 사유로 자주 위반한 회원은 관리자가 이 수를 보고 기간을 올린다.
 * reasons는 모든 사유(SanctionReason 순서)마다 최근 1년 안의 위반 횟수와, 그 사유로 이번에 제한할 때 권장하는 기간이다.
 * 화면은 사유를 고르면 여기서 권장 기간을 찾는다(규칙은 SanctionReason에만 둔다).
 * 제재 여러 개와 지금 시각으로 만들어서 from(entity) 대신 SanctionHistoryRules(port/in/lib)가 만든다.
 */
public record AdminMemberSanctionsResponse(int violationCount, int recentViolationCount, List<ReasonCount> reasons,
                                           List<Entry> sanctions) {

    /**
     * 사유 하나. recentCount는 최근 1년(SanctionReason.RECENT) 안에 시작된 제재 중 오처분 취소를 뺀 수(감경은 넣는다).
     * recommendedPeriod는 이 사유로 이번에 제한할 때 권장하는 기간 slug(예: "7d", "permanent")
     */
    public record ReasonCount(String reason, String reasonLabel, boolean severe, int recentCount,
                              String recommendedPeriod) {
    }

    /**
     * 제재 하나. endsAt이 null이면 영구. active는 지금 이 제재로 제한 중인지.
     * releasedAt·releaseType·releaseTypeLabel은 관리자가 일찍 풀었을 때만 있고, 기간이 끝나 저절로 풀렸으면 null
     */
    public record Entry(Long id, String reason, String reasonLabel, String detail, LocalDateTime startedAt,
                        LocalDateTime endsAt, boolean active, LocalDateTime releasedAt, String releaseType,
                        String releaseTypeLabel) {
    }
}
