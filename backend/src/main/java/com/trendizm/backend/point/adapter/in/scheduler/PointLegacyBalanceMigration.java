package com.trendizm.backend.point.adapter.in.scheduler;

import com.trendizm.backend.point.application.port.PointService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * 묶음 테이블(point_lots)이 생기기 전에 받은 잔액을 묶음으로 옮긴다.
 * 웹 서버가 요청을 받기 전에 옮겨야 한다. 그사이 적립을 받으면 묶음이 생겨 옮길 대상에서 빠지기 때문이다.
 * 그래서 ApplicationRunner(웹 서버가 열린 뒤 실행) 대신, 모든 빈을 만든 직후·웹 서버를 시작하기 전에 불리는
 * SmartInitializingSingleton에서 부른다. 다 옮긴 뒤에는 대상 조회 한 번으로 끝난다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PointLegacyBalanceMigration implements SmartInitializingSingleton {

    private final PointService pointService;

    @Override
    public void afterSingletonsInstantiated() {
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
