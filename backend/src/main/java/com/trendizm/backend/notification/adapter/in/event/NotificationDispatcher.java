package com.trendizm.backend.notification.adapter.in.event;

import com.trendizm.backend.notification.application.dto.command.CreateNotificationCommand;
import com.trendizm.backend.notification.application.port.NotificationService;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * 이벤트 리스너(LookupNotificationListener, AccuseNotificationListener)가 만든 알림을 알림 전용 스레드 1개에서 저장한다.
 * - 리스너는 커밋된 뒤(@TransactionalEventListener 기본값 AFTER_COMMIT) 불린다. 요청 스레드에서 알림을 저장하면, 커밋 뒤에도
 *   요청이 DB 연결을 아직 쥔 채로 연결을 하나 더 빌린다. 투표가 연결 풀 크기(10)만큼 몰리면 모두가 두 번째 연결을
 *   기다리며 멈추고, 30초 뒤 타임아웃까지 서버의 모든 DB 요청이 막힌다. 전용 스레드는 한 번에 연결 하나만 쓴다.
 * - 대기열이 차면(MAX_QUEUE) 그 알림은 버리고 로그만 남긴다. 알림 때문에 원래 작업이 느려지거나 실패하지 않게 한다.
 * - 알림을 만들다 실패해도 로그만 남긴다. 원래 작업(투표, 숨김 등)은 이미 성공했다.
 * - 실행기를 Spring 빈(Executor)으로 등록하지 않는다. 등록하면 Spring Boot가 기본 실행기(applicationTaskExecutor)를
 *   만들지 않아 다른 비동기 기능까지 이 스레드 하나를 쓰게 된다.
 */
@Slf4j
@Component
public class NotificationDispatcher {

    static final int MAX_QUEUE = 1_000;

    private final NotificationService notificationService;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    /** 맡겼지만 아직 끝나지 않은 알림 수. 실행기의 작업 수는 대기열에서 꺼낸 직후 잠깐 0으로 보여서 따로 센다 */
    private final AtomicInteger pending = new AtomicInteger();

    public NotificationDispatcher(NotificationService notificationService) {
        this.notificationService = notificationService;
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("notification-");
        executor.setRejectedExecutionHandler((task, pool) -> {
            pending.decrementAndGet();
            log.warn("알림 대기열이 가득 차서 알림 하나를 버림");
        });
        // 서버를 끌 때 대기 중인 알림을 최대 5초까지 마저 저장한다(Docker는 10초 뒤 강제 종료)
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        executor.initialize();
    }

    /** 받는 회원 한 명에게 알림을 만든다 */
    public void notifyLater(CreateNotificationCommand command) {
        run(command, () -> notificationService.notify(command));
    }

    /** 관리자 전원에게 알림을 만든다 */
    public void notifyAdminsLater(CreateNotificationCommand command) {
        run(command, () -> notificationService.notifyAdmins(command));
    }

    /** 처리 중이거나 기다리는 알림이 없는지. 테스트가 알림 저장이 끝나기를 기다릴 때 쓴다 */
    public boolean isIdle() {
        return pending.get() == 0;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    private void run(CreateNotificationCommand command, Runnable task) {
        pending.incrementAndGet();
        executor.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("알림 저장 실패 type={} receiverId={}", command.type(), command.receiverId(), e);
            } finally {
                pending.decrementAndGet();
            }
        });
    }
}
