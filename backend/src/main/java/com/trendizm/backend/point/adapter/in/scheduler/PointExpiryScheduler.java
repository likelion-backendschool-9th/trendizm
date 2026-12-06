package com.trendizm.backend.point.adapter.in.scheduler;

import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.PointService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 포인트 정기 작업.
 * - 매일 새벽 3시 10분(한국 시간): 받은 지 1년이 지난 적립 포인트를 소멸시킨다(EXPIRE). 서버가 꺼져 있었으면 다음 실행에서 함께 처리된다.
 *   스케줄러가 돌기 전이라도 포인트를 쓸 때 만료된 묶음은 먼저 소멸시키므로, 만료된 포인트로 결제되지는 않는다.
 * - 10분마다: PG 응답을 알 수 없었거나 접수만 된(REQUESTED) 환불을 PG에 다시 조회해 마무리하거나 되돌린다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PointExpiryScheduler {

    private final PointService pointService;
    private final PointChargeService chargeService;

    @Scheduled(cron = "0 10 3 * * *", zone = "Asia/Seoul")
    public void expire() {
        try {
            int amount = pointService.expireDuePoints();
            if (amount > 0) {
                log.info("기한이 지난 적립 포인트 {}P를 소멸시킴", amount);
            }
        } catch (RuntimeException e) {
            log.error("적립 포인트 소멸 실패. 다음 실행에서 다시 시도한다", e);
        }
    }

    @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Seoul")
    public void resolvePendingRefunds() {
        try {
            int count = chargeService.resolvePendingRefunds();
            if (count > 0) {
                log.info("환불 중이던 충전 {}건을 마무리하거나 되돌림", count);
            }
        } catch (RuntimeException e) {
            log.error("환불 중인 충전 마무리 실패. 다음 실행에서 다시 시도한다", e);
        }
    }
}
