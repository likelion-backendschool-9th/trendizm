package com.trendizm.backend.aianalysis.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.lookup.domain.entity.Meme;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AiAnalysisTest {

    @Test
    @DisplayName("대상 이름 memes는 lookup의 Meme 테이블 이름과 같다(aianalysis는 lookup 엔티티를 참조할 수 없어 적어 둔다)")
    void 대상_이름() {
        assertThat(AiAnalysis.MEMES).isEqualTo(Meme.TABLE_NAME);
    }

    @Test
    @DisplayName("표시되면 이유가 없을 때 기타로 두고 설명은 300자로 자르며, 다시 표시되면 관리자 확인을 비운다. 표시가 풀리면 이유·설명을 지운다")
    void 결과_저장() {
        AiAnalysis analysis = AiAnalysis.create(AiAnalysis.MEMES, 1L, "h1");
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);

        analysis.complete(true, null, "가".repeat(400), null, "m", now);
        assertThat(analysis.getReason()).hasToString("ETC");
        assertThat(analysis.getExplanation()).hasSize(AiAnalysis.MAX_EXPLANATION_LENGTH);
        analysis.check(7L, now);
        assertThat(analysis.needsCheck()).isFalse();

        analysis.requestAgain("h2");
        analysis.complete(true, null, "다시", null, "m", now);
        assertThat(analysis.needsCheck()).isTrue();
        assertThat(analysis.getCheckedBy()).isNull();

        analysis.complete(false, null, "무시", null, "m", now);
        assertThat(analysis.getReason()).isNull();
        assertThat(analysis.getExplanation()).isNull();
        assertThat(analysis.needsCheck()).isFalse();
    }
}
