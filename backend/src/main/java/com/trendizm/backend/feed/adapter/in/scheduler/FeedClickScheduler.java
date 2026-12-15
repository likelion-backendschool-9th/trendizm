package com.trendizm.backend.feed.adapter.in.scheduler;

import com.trendizm.backend.feed.application.port.FeedClickService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 피드 클릭 반영. 1분마다(앞 실행이 끝난 뒤 1분) 5분 동안 누르지 않은 회원(피드 페이지를 떠났다고 본다)의 클릭을 반영한다.
 * 서버가 꺼져 있던 동안 모인 클릭은 Redis에 남아 있다가 다음 실행에서 반영된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedClickScheduler {

    private final FeedClickService feedClickService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void flushIdleClicks() {
        try {
            int users = feedClickService.flushIdleClicks();
            if (users > 0) {
                log.info("피드 클릭 반영: 회원 {}명", users);
            }
        } catch (RuntimeException e) {
            log.error("피드 클릭 반영 실패. 다음 실행에서 다시 시도한다", e);
        }
    }
}
