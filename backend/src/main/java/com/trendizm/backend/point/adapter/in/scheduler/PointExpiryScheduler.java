package com.trendizm.backend.point.adapter.in.scheduler;

import com.trendizm.backend.point.application.port.PointService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 포인트 묶음 정기 작업.
 * - 매일 새벽 3시 10분(한국 시간): 받은 지 1년이 지난 무료 포인트를 소멸시킨다(EXPIRE). 서버가 꺼져 있었으면 다음 실행에서 함께 처리된다.
 *   스케줄러가 돌기 전이라도 포인트를 쓸 때 만료된 묶음은 먼저 소멸시키므로, 만료된 포인트로 결제되지는 않는다.
 * - 서버가 시작할 때: 묶음 테이블이 생기기 전에 받은 잔액을 묶음으로 옮긴다(이미 옮긴 회원은 건너뛴다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PointExpiryScheduler implements ApplicationRunner {

    private final PointService pointService;

    @Scheduled(cron = "0 10 3 * * *", zone = "Asia/Seoul")
    public void expire() {
        try {
            int amount = pointService.expireDuePoints();
            if (amount > 0) {
                log.info("기한이 지난 무료 포인트 {}P를 소멸시킴", amount);
            }
        } catch (RuntimeException e) {
            log.error("무료 포인트 소멸 실패. 다음 실행에서 다시 시도한다", e);
        }
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int count = pointService.migrateLegacyBalances();
            if (count > 0) {
                log.info("기존 포인트 잔액 {}명을 묶음으로 옮김", count);
            }
        } catch (RuntimeException e) {
            log.error("기존 포인트 잔액을 묶음으로 옮기지 못함. 다음 시작에서 다시 시도한다", e);
        }
    }
}
