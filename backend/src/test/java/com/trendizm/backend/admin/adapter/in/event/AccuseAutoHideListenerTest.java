package com.trendizm.backend.admin.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.accuse.application.event.AccuseAutoHideReachedEvent;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.global.error.BusinessException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 신고 누적 자동 숨김 리스너(#210). 신고 트랜잭션이 커밋된 뒤 전용 스레드에서 관리자 처리를 부르고,
 * 숨기다 실패해도 예외가 신고한 쪽(커밋한 쪽)으로 올라가지 않는지 본다
 */
@SpringBootTest
class AccuseAutoHideListenerTest {

    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private AccuseAutoHideListener listener;
    @MockitoBean private AdminModerationService moderationService;

    @Test
    @DisplayName("커밋된 뒤 요청 스레드가 아닌 전용 스레드에서 자동 숨김을 부르고, 숨기다 실패해도 예외가 신고 쪽으로 올라가지 않는다")
    void 커밋_뒤_자동_숨김() {
        String requestThread = Thread.currentThread().getName();
        AtomicReference<String> hideThread = new AtomicReference<>();
        doAnswer(invocation -> {
            hideThread.set(Thread.currentThread().getName());
            throw new BusinessException(AdminErrorCode.ADMIN_TARGET_NOT_FOUND);
        }).when(moderationService).autoHide("memes", 7L);

        assertThatCode(() -> transactionTemplate.executeWithoutResult(
                status -> eventPublisher.publishEvent(new AccuseAutoHideReachedEvent("memes", 7L, 10))))
                .doesNotThrowAnyException();
        verify(moderationService, timeout(5_000)).autoHide("memes", 7L);
        awaitIdle();
        assertThat(hideThread.get()).startsWith("accuse-auto-hide-").isNotEqualTo(requestThread);
    }

    @Test
    @DisplayName("커밋되지 않은(롤백된) 신고는 자동 숨김을 부르지 않는다")
    void 롤백되면_부르지_않음() {
        transactionTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(new AccuseAutoHideReachedEvent("memes", 8L, 10));
            status.setRollbackOnly();
        });
        awaitIdle();
        verify(moderationService, never()).autoHide("memes", 8L);
    }

    private void awaitIdle() {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!listener.isIdle() && System.currentTimeMillis() < deadline) {
            Thread.onSpinWait();
        }
        assertThat(listener.isIdle()).isTrue();
    }
}
