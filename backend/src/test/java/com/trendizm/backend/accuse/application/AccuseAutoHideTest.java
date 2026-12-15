package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.event.AccuseAutoHideReachedEvent;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import jakarta.persistence.EntityManager;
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
    @Autowired private EntityManager entityManager;

    private void accuse(Long targetId, Long userId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(TARGET, targetId, 99L, userId, "hate", null));
    }

    private List<AccuseAutoHideReachedEvent> reached() {
        return events.stream(AccuseAutoHideReachedEvent.class).toList();
    }

    @Test
    @DisplayName("저장된 적이 없으면 꺼짐·기준 10이고, 켜고 기준을 바꾸면 다시 읽어도 남는다")
    void 설정() {
        assertThat(accuseService.getAutoHideSetting()).isEqualTo(new AdminAccusesAutoHideResponse(false, 10, 3, 100));

        accuseService.changeAutoHideSetting(true, 4);
        assertThat(accuseService.getAutoHideSetting()).isEqualTo(new AdminAccusesAutoHideResponse(true, 4, 3, 100));
        accuseService.changeAutoHideSetting(false, 12);
        assertThat(accuseService.getAutoHideSetting()).isEqualTo(new AdminAccusesAutoHideResponse(false, 12, 3, 100));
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
    @DisplayName("켜져 있으면 대기 신고가 자동 숨김 기준 수 이상일 때마다 이벤트를 낸다(숨기면 대기 신고가 닫혀 멈춘다). 꺼져 있으면 내지 않는다")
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
        assertThat(reached()).containsExactly(
                new AccuseAutoHideReachedEvent(TARGET, 11L, 4), new AccuseAutoHideReachedEvent(TARGET, 11L, 5));
    }

    @Test
    @DisplayName("켜기 전에 기준을 넘은 글도, 기준을 낮춰 이미 넘은 글도 다음 신고 때 이벤트가 나간다")
    void 이미_넘은_글() {
        for (long user = 1; user <= 6; user++) {
            accuse(20L, user);
        }
        for (long user = 1; user <= 4; user++) {
            accuse(21L, user);
        }
        accuseService.changeAutoHideSetting(true, 5);
        accuse(20L, 7L);
        accuse(21L, 5L);
        assertThat(reached()).containsExactly(
                new AccuseAutoHideReachedEvent(TARGET, 20L, 7), new AccuseAutoHideReachedEvent(TARGET, 21L, 5));

        // 기준을 10으로 올렸다가 3으로 낮추면, 대기 신고 7건인 20번 글은 다음 신고 때 나간다
        accuseService.changeAutoHideSetting(true, 10);
        accuse(20L, 8L);
        assertThat(reached()).hasSize(2);
        accuseService.changeAutoHideSetting(true, 3);
        accuse(20L, 9L);
        assertThat(reached()).last().isEqualTo(new AccuseAutoHideReachedEvent(TARGET, 20L, 9));
    }

    @Test
    @DisplayName("확정은 자동 숨김만 숨김으로 바꾸고 처리 시각은 그대로다. 조치 수에 들어가고, 없으면 0이다")
    void 확정() {
        accuse(30L, 1L);
        accuse(30L, 2L);
        accuse(31L, 1L);
        accuseService.closeOpenAccuses(TARGET, 30L, "auto_hidden");
        accuseService.closeOpenAccuses(TARGET, 31L, "dismissed");
        List<AccuseDetailResponse> before = accuseService.getClosedAccuses(TARGET, 30L);
        assertThat(before).extracting(AccuseDetailResponse::closeAction).containsOnly("auto_hidden");
        assertThat(accuseService.getReceivedAccuseStats(99L).actioned()).isZero();

        assertThat(accuseService.confirmAutoHide(TARGET, 30L)).isEqualTo(2);

        List<AccuseDetailResponse> after = accuseService.getClosedAccuses(TARGET, 30L);
        assertThat(after).extracting(AccuseDetailResponse::closeAction).containsOnly("hidden");
        assertThat(after).extracting(AccuseDetailResponse::closedAt)
                .containsExactlyElementsOf(before.stream().map(AccuseDetailResponse::closedAt).toList());
        assertThat(accuseService.getReceivedAccuseStats(99L).actioned()).isEqualTo(1);
        assertThat(accuseService.getClosedAccuses(TARGET, 31L))
                .extracting(AccuseDetailResponse::closeAction).containsExactly("dismissed");
        assertThat(accuseService.confirmAutoHide(TARGET, 30L)).isZero();
        assertThat(accuseService.confirmAutoHide(TARGET, 99L)).isZero();
        assertThat(reached()).isEmpty();
    }

    @Test
    @DisplayName("확정은 가장 최근 자동 숨김 묶음만 바꾼다. 앞선 자동 숨김(관리자가 숨김을 푼 것)의 신고는 자동 숨김 그대로다")
    void 확정_최근_묶음만() {
        accuse(40L, 1L);
        accuse(40L, 2L);
        accuseService.closeOpenAccuses(TARGET, 40L, "auto_hidden");
        // 1차 자동 숨김을 하루 전으로 옮겨 2차와 처리 시각을 확실히 나눈다(관리자가 그사이 숨김을 풀었다고 본다)
        entityManager.flush();
        entityManager.createNativeQuery(
                "UPDATE accuses SET closed_at = closed_at - INTERVAL '1' DAY WHERE target = 'memes' AND target_id = 40")
                .executeUpdate();
        entityManager.clear();
        accuse(40L, 3L);
        accuse(40L, 4L);
        accuse(40L, 5L);
        accuseService.closeOpenAccuses(TARGET, 40L, "auto_hidden");

        assertThat(accuseService.confirmAutoHide(TARGET, 40L)).isEqualTo(3);

        assertThat(accuseService.getClosedAccuses(TARGET, 40L)).extracting(AccuseDetailResponse::closeAction)
                .containsExactlyInAnyOrder("hidden", "hidden", "hidden", "auto_hidden", "auto_hidden");
        // 다시 확정해도(다른 관리자가 겹쳐 누름) 가장 최근 묶음이 이미 숨김이라 앞선 자동 숨김은 바뀌지 않는다
        assertThat(accuseService.confirmAutoHide(TARGET, 40L)).isZero();
        assertThat(accuseService.getClosedAccuses(TARGET, 40L)).extracting(AccuseDetailResponse::closeAction)
                .containsExactlyInAnyOrder("hidden", "hidden", "hidden", "auto_hidden", "auto_hidden");
    }
}
