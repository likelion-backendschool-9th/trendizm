package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.event.AccuseThresholdReachedEvent;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이벤트를 일반 @EventListener(커밋 전, 같은 트랜잭션)로 받는 쪽에서 DB 제약 오류가 나도,
 * 신고 저장의 중복 처리(ACCUSE_ALREADY_EXISTS, 409)로 바뀌지 않고 원래 오류가 그대로 나가는지 확인한다.
 * 이 테스트에만 오류를 내는 리스너를 등록한다(기준 수는 테스트 설정의 3).
 */
@SpringBootTest
@Transactional
class AccuseEventListenerErrorTest {

    @Autowired
    private AccuseService accuseService;

    @TestConfiguration
    static class FailingListenerConfig {

        @EventListener
        void onThresholdReached(AccuseThresholdReachedEvent event) {
            throw new DataIntegrityViolationException("알림 저장 중 제약 위반 (테스트)");
        }
    }

    private void accuse(Long userId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand("memes", 10L, 99L, userId, "hate", null));
    }

    @Test
    @DisplayName("리스너에서 난 DB 제약 오류는 409(이미 신고함)로 바뀌지 않고 그대로 나간다")
    void 리스너_오류는_중복_신고가_아니다() {
        accuse(1L);
        accuse(2L);

        assertThatThrownBy(() -> accuse(3L))
                .isInstanceOf(DataIntegrityViolationException.class)
                .isNotInstanceOf(BusinessException.class)
                .hasMessageContaining("알림 저장");
    }
}
