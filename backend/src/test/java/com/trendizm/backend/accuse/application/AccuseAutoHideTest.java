package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.AccuseAutoHideReachedEvent;
import com.trendizm.backend.accuse.application.dto.AccuseSettingResponse;
import com.trendizm.backend.accuse.application.dto.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 신고 누적 자동 숨김 설정과 이벤트(#210). 숨기는 일은 관리자 계층이 한다(AdminModerationServiceTest) */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class AccuseAutoHideTest {

    private static final String TARGET = "memes";

    @Autowired private AccuseService accuseService;
    @Autowired private ApplicationEvents events;

    private void accuse(Long targetId, Long userId) {
        accuseService.accuse(new CreateAccuseCommand(TARGET, targetId, 99L, userId, "hate", null));
    }

    private List<AccuseAutoHideReachedEvent> reached() {
        return events.stream(AccuseAutoHideReachedEvent.class).toList();
    }

    @Test
    @DisplayName("저장된 적이 없으면 꺼짐·기준 10이고, 켜고 기준을 바꾸면 다시 읽어도 남는다")
    void 설정() {
        assertThat(accuseService.getAutoHideSetting()).isEqualTo(new AccuseSettingResponse(false, 10, 3, 100));

        accuseService.changeAutoHideSetting(true, 4);
        assertThat(accuseService.getAutoHideSetting()).isEqualTo(new AccuseSettingResponse(true, 4, 3, 100));
        accuseService.changeAutoHideSetting(false, 12);
        assertThat(accuseService.getAutoHideSetting()).isEqualTo(new AccuseSettingResponse(false, 12, 3, 100));
    }

    @Test
    @DisplayName("기준 수가 3~100 밖이면 ACCUSE_INVALID_AUTO_HIDE_THRESHOLD")
    void 기준_범위() {
        for (int threshold : new int[] {2, 101}) {
            assertThatThrownBy(() -> accuseService.changeAutoHideSetting(true, threshold))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(AccuseErrorCode.ACCUSE_INVALID_AUTO_HIDE_THRESHOLD);
        }
    }

    @Test
    @DisplayName("켜져 있으면 대기 신고가 자동 숨김 기준 수에 처음 닿을 때 한 번만 이벤트를 낸다. 꺼져 있으면 내지 않는다")
    void 이벤트() {
        for (long user = 1; user <= 4; user++) {
            accuse(10L, user);
        }
        assertThat(reached()).isEmpty();

        accuseService.changeAutoHideSetting(true, 4);
        for (long user = 1; user <= 3; user++) {
            accuse(11L, user);
        }
        assertThat(reached()).isEmpty();
        accuse(11L, 4L);
        accuse(11L, 5L);
        assertThat(reached()).containsExactly(new AccuseAutoHideReachedEvent(TARGET, 11L, 4));
    }
}
