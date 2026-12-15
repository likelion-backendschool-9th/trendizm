package com.trendizm.backend.accuse.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.domain.enums.AccuseCloseAction;
import com.trendizm.backend.accuse.domain.enums.AccuseReason;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AccuseTest {

    @Test
    @DisplayName("새 신고는 처리 대기 중이고, 처리하면 처리 시각과 처리가 들어간다")
    void 처리() {
        Accuse accuse = Accuse.create("memes", 1L, 3L, 2L, AccuseReason.HATE, null, null);
        assertThat(accuse.isOpen()).isTrue();

        LocalDateTime now = LocalDateTime.of(2026, 11, 26, 12, 0);
        assertThat(accuse.getCloseAction()).isNull();
        accuse.close(now, AccuseCloseAction.HIDDEN);

        assertThat(accuse.isOpen()).isFalse();
        assertThat(accuse.getClosedAt()).isEqualTo(now);
        assertThat(accuse.getCloseAction()).isEqualTo(AccuseCloseAction.HIDDEN);
    }

    @Test
    @DisplayName("이미 처리된 신고를 다시 처리해도 처음 처리한 시각과 처리를 그대로 둔다")
    void 다시_처리() {
        Accuse accuse = Accuse.create("memes", 1L, 3L, 2L, AccuseReason.HATE, null, null);
        LocalDateTime first = LocalDateTime.of(2026, 11, 26, 12, 0);
        accuse.close(first, AccuseCloseAction.DISMISSED);

        accuse.close(first.plusHours(1), AccuseCloseAction.HIDDEN);

        assertThat(accuse.getClosedAt()).isEqualTo(first);
        assertThat(accuse.getCloseAction()).isEqualTo(AccuseCloseAction.DISMISSED);
    }

    @Test
    @DisplayName("자동 숨김만 위반 확정으로 숨김이 되고, 처리 시각은 그대로다. 다른 처리는 바뀌지 않는다")
    void 자동_숨김_확정() {
        Accuse autoHidden = Accuse.create("memes", 1L, 3L, 2L, AccuseReason.HATE, null, null);
        LocalDateTime hiddenAt = LocalDateTime.of(2026, 12, 7, 9, 0);
        autoHidden.close(hiddenAt, AccuseCloseAction.AUTO_HIDDEN);

        assertThat(autoHidden.confirmAutoHide()).isTrue();

        assertThat(autoHidden.getCloseAction()).isEqualTo(AccuseCloseAction.HIDDEN);
        assertThat(autoHidden.getClosedAt()).isEqualTo(hiddenAt);
        assertThat(autoHidden.confirmAutoHide()).isFalse();

        Accuse dismissed = Accuse.create("memes", 1L, 3L, 4L, AccuseReason.AD, null, null);
        dismissed.close(hiddenAt, AccuseCloseAction.DISMISSED);
        assertThat(dismissed.confirmAutoHide()).isFalse();
        assertThat(dismissed.getCloseAction()).isEqualTo(AccuseCloseAction.DISMISSED);
    }

    @Test
    @DisplayName("신고 내용은 앞뒤 공백을 지우고, 보이는 글자가 없으면 null로 저장한다")
    void 내용_정리() {
        assertThat(Accuse.create("memes", 1L, 3L, 2L, AccuseReason.ETC, "  광고 링크  ", null).getDescription())
                .isEqualTo("광고 링크");
        assertThat(Accuse.create("memes", 1L, 3L, 2L, AccuseReason.AD, "   ", null).getDescription()).isNull();
        assertThat(Accuse.create("memes", 1L, 3L, 2L, AccuseReason.AD, null, null).getDescription()).isNull();
        assertThat(Accuse.create("memes", 1L, 3L, 2L, AccuseReason.AD, "\u200B\u3164", null).getDescription()).isNull();
    }

    @Test
    @DisplayName("대상 테이블 이름이 비었거나 30자를 넘으면 IllegalArgumentException (호출한 도메인의 잘못)")
    void 잘못된_대상() {
        for (String target : new String[] {null, "", "  ", "a".repeat(31)}) {
            assertThatThrownBy(() -> Accuse.create(target, 1L, 3L, 2L, AccuseReason.HATE, null, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(Accuse.create("a".repeat(30), 1L, 3L, 2L, AccuseReason.HATE, null, null).getTarget()).hasSize(30);
    }
}
