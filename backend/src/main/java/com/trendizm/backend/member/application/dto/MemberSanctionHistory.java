package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.MemberSanction;
import java.time.LocalDateTime;
import java.util.List;

/** 회원의 제재 이력(최근 것부터). violationCount는 잘못 제한해서 취소한 것을 뺀 수 */
public record MemberSanctionHistory(int violationCount, List<Entry> sanctions) {

    /**
     * 제재 하나. endsAt이 null이면 영구. active는 지금 이 제재로 제한 중인지.
     * releasedAt·releaseType·releaseTypeLabel은 관리자가 일찍 풀었을 때만 있고, 기간이 끝나 저절로 풀렸으면 null
     */
    public record Entry(Long id, String reason, String reasonLabel, String detail, LocalDateTime startedAt,
                        LocalDateTime endsAt, boolean active, LocalDateTime releasedAt, String releaseType,
                        String releaseTypeLabel) {

        private static Entry from(MemberSanction sanction, LocalDateTime now) {
            boolean released = sanction.getReleaseType() != null;
            return new Entry(sanction.getId(), sanction.getReason().slug(), sanction.getReason().getLabel(),
                    sanction.getDetail(), sanction.getStartedAt(), sanction.getEndsAt(), sanction.isActive(now),
                    sanction.getReleasedAt(),
                    released ? sanction.getReleaseType().slug() : null,
                    released ? sanction.getReleaseType().getLabel() : null);
        }
    }

    public static MemberSanctionHistory from(List<MemberSanction> sanctions, LocalDateTime now) {
        return new MemberSanctionHistory(
                (int) sanctions.stream().filter(MemberSanction::isViolation).count(),
                sanctions.stream().map(sanction -> Entry.from(sanction, now)).toList());
    }
}
