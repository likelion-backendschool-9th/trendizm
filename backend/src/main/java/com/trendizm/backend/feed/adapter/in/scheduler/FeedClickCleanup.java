package com.trendizm.backend.feed.adapter.in.scheduler;

import com.trendizm.backend.feed.application.port.FeedClickService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 새벽 4시 40분(한국 시간): 보관 기간(마지막으로 누른 지 90일)이 지난 피드 클릭 기록을 지운다.
 * 서버가 꺼져 있었으면 다음 실행에서 함께 지운다. 활동 기록 정리(activity ActivityLogCleanup, 4시 30분)와 시각을 나눈다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedClickCleanup {

    private final FeedClickService feedClickService;

    @Scheduled(cron = "0 40 4 * * *", zone = "Asia/Seoul")
    public void deleteExpired() {
        try {
            int deleted = feedClickService.deleteExpiredClicks();
            if (deleted > 0) {
                log.info("보관 기간이 지난 피드 클릭 기록 {}건을 지움", deleted);
            }
        } catch (RuntimeException e) {
            log.error("피드 클릭 기록 정리 실패. 다음 실행에서 다시 시도한다", e);
        }
    }
}
