package com.trendizm.backend.admin.adapter.in.event;

import com.trendizm.backend.accuse.application.dto.AccuseAutoHideReachedEvent;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 신고 누적 자동 숨김(#210). 신고가 커밋된 뒤 자동 숨김 기준에 닿은 대상을 숨긴다.
 * - 커밋이 끝난 뒤라 새 트랜잭션(REQUIRES_NEW)을 열어 부른다. 그냥 부르면 끝난 트랜잭션에 이어 붙어 저장되지 않는다.
 * - 새 트랜잭션은 메서드에 @Transactional로 걸지 않고 안에서 열고, 예외는 그 바깥에서 잡는다. 메서드에 걸면 안에서 잡아도
 *   트랜잭션이 롤백 전용으로 남아 끝날 때 예외가 나고, 그 예외가 커밋 뒤 콜백을 타고 신고 요청까지 올라가 신고는 저장됐는데 500이 된다.
 * - 숨기다 실패해도(대상이 그사이 지워짐 등) 신고 자체는 이미 저장됐으므로 로그만 남긴다. 관리자는 신고 내역에서 그대로 볼 수 있다
 */
@Slf4j
@Component
public class AccuseAutoHideListener {

    private final AdminModerationService moderationService;
    private final TransactionTemplate requiresNew;

    public AccuseAutoHideListener(AdminModerationService moderationService, PlatformTransactionManager transactionManager) {
        this.moderationService = moderationService;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAutoHideReached(AccuseAutoHideReachedEvent event) {
        try {
            requiresNew.executeWithoutResult(status -> moderationService.autoHide(event.target(), event.targetId()));
        } catch (RuntimeException e) {
            log.warn("신고 누적 자동 숨김 실패 target={} targetId={}", event.target(), event.targetId(), e);
        }
    }
}
