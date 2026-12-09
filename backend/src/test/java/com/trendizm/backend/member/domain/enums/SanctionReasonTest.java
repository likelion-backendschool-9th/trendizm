package com.trendizm.backend.member.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 사유별 권장 기간 단계(#186) */
class SanctionReasonTest {

    @Test
    @DisplayName("일반 사유는 1일 → 3일 → 7일 → 30일 → 영구, 그 뒤로도 영구다")
    void 일반_사유_단계() {
        assertThat(IntStream.rangeClosed(0, 6).mapToObj(SanctionReason.ABUSE::recommendedPeriod).toList())
                .containsExactly(SanctionPeriod.DAY_1, SanctionPeriod.DAY_3, SanctionPeriod.DAY_7, SanctionPeriod.DAY_30,
                        SanctionPeriod.PERMANENT, SanctionPeriod.PERMANENT, SanctionPeriod.PERMANENT);
    }

    @Test
    @DisplayName("중대 사유(선정적 게시물·개인정보 노출·사칭)는 7일 → 30일 → 영구로 시작이 무겁다")
    void 중대_사유_단계() {
        assertThat(Arrays.stream(SanctionReason.values()).filter(SanctionReason::isSevere))
                .containsExactly(SanctionReason.SEXUAL, SanctionReason.PRIVACY, SanctionReason.IMPERSONATION);
        assertThat(IntStream.rangeClosed(0, 4).mapToObj(SanctionReason.PRIVACY::recommendedPeriod).toList())
                .containsExactly(SanctionPeriod.DAY_7, SanctionPeriod.DAY_30, SanctionPeriod.PERMANENT,
                        SanctionPeriod.PERMANENT, SanctionPeriod.PERMANENT);
    }
}
