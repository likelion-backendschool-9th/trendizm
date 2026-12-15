package com.trendizm.backend.admin.adapter.in.event;

import com.trendizm.backend.accuse.application.event.AccuseAutoHideReachedEvent;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 신고 누적 자동 숨김(#210). 신고가 커밋된 뒤 자동 숨김 기준 이상인 대상을 숨긴다.
 * - 숨기는 일은 자동 숨김 전용 스레드 1개에서 한다. 커밋 뒤 리스너는 신고 요청 스레드에서 불리는데, 그 요청은 아직 DB 연결을
 *   쥐고 있어 여기서 새 트랜잭션을 열면 연결을 하나 더 빌린다. 신고가 연결 풀 크기만큼 몰리면 모두 두 번째 연결을 기다리며 멈춘다
 *   (NotificationDispatcher와 같은 이유). 전용 스레드는 한 번에 연결 하나만 쓰고, 신고한 사람의 응답도 숨김을 기다리지 않는다.
 *   같은 대상의 이벤트가 겹쳐도 차례로 처리되어, 뒤의 것은 대기 신고가 없어 아무 일도 하지 않는다.
 * - 새 트랜잭션(REQUIRES_NEW)은 메서드에 @Transactional로 걸지 않고 작업 안에서 열고, 예외는 그 바깥에서 잡는다.
 *   신고 트랜잭션은 이미 끝났고, 메서드에 걸면 안에서 잡아도 롤백 전용으로 남아 끝날 때 예외가 난다.
 * - 숨기다 실패하거나(대상이 그사이 지워짐 등) 대기열이 차서 버려도 신고 자체는 이미 저장됐으므로 로그만 남긴다.
 *   대기 신고가 기준 이상으로 남아 있어 다음 신고 때 다시 시도한다. 관리자는 신고 내역에서 그대로 볼 수 있다.
 * - 실행기를 Spring 빈(Executor)으로 등록하지 않는다. 등록하면 Spring Boot가 기본 실행기(applicationTaskExecutor)를
 *   만들지 않아 다른 비동기 기능까지 이 스레드 하나를 쓰게 된다
 */
@Slf4j
@Component
public class AccuseAutoHideListener {

    static final int MAX_QUEUE = 1_000;

    private final AdminModerationService moderationService;
    private final TransactionTemplate requiresNew;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    /** 맡겼지만 아직 끝나지 않은 작업 수. 실행기의 작업 수는 대기열에서 꺼낸 직후 잠깐 0으로 보여서 따로 센다 */
    private final AtomicInteger pending = new AtomicInteger();

    public AccuseAutoHideListener(AdminModerationService moderationService, PlatformTransactionManager transactionManager) {
        this.moderationService = moderationService;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("accuse-auto-hide-");
        executor.setRejectedExecutionHandler((task, pool) -> {
            pending.decrementAndGet();
            log.warn("자동 숨김 대기열이 가득 차서 하나를 버림(다음 신고 때 다시 시도)");
        });
        // 서버를 끌 때 대기 중인 작업을 최대 5초까지 마저 처리한다(Docker는 10초 뒤 강제 종료)
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        executor.initialize();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAutoHideReached(AccuseAutoHideReachedEvent event) {
        pending.incrementAndGet();
        executor.execute(() -> {
            try {
                requiresNew.executeWithoutResult(status -> moderationService.autoHide(event.target(), event.targetId()));
            } catch (RuntimeException e) {
                log.warn("신고 누적 자동 숨김 실패 target={} targetId={}", event.target(), event.targetId(), e);
            } finally {
                pending.decrementAndGet();
            }
        });
    }

    /** 처리 중이거나 기다리는 자동 숨김이 없는지. 테스트가 숨김이 끝나기를 기다릴 때 쓴다 */
    public boolean isIdle() {
        return pending.get() == 0;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
