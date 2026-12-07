package com.trendizm.backend.admin.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.accuse.application.dto.AccuseAutoHideReachedEvent;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.global.error.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 신고 누적 자동 숨김 리스너(#210). 신고 트랜잭션이 커밋된 뒤 관리자 처리를 부르고,
 * 숨기다 실패해도 예외가 신고한 쪽(커밋한 쪽)으로 올라가지 않는지 본다
 */
@SpringBootTest
class AccuseAutoHideListenerTest {

    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private AdminModerationService moderationService;

    @Test
    @DisplayName("커밋된 뒤 자동 숨김을 부르고, 숨기다 실패해도 예외가 신고 쪽으로 올라가지 않는다")
    void 커밋_뒤_자동_숨김() {
        doThrow(new BusinessException(AdminErrorCode.ADMIN_TARGET_NOT_FOUND)).when(moderationService).autoHide("memes", 7L);

        assertThatCode(() -> transactionTemplate.executeWithoutResult(
                status -> eventPublisher.publishEvent(new AccuseAutoHideReachedEvent("memes", 7L, 10))))
                .doesNotThrowAnyException();
        verify(moderationService).autoHide("memes", 7L);
    }
}
