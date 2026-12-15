package com.trendizm.backend.aianalysis.adapter.in.scheduler;

import com.trendizm.backend.aianalysis.application.port.AiAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 몫을 다 써서 대기로 남았거나 실패한 AI 검토를 다시 한다.
 * Gemini 하루 한도는 태평양 시간 자정(한국 시간 17시, 서머타임이면 16시)에 다시 채워지므로 그 뒤인 17시 10분에 돈다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiAnalysisRetryScheduler {

    private final AiAnalysisService aiAnalysisService;

    @Scheduled(cron = "0 10 17 * * *", zone = "Asia/Seoul")
    public void retry() {
        int queued = aiAnalysisService.retryPending();
        if (queued > 0) {
            log.info("AI 검토 다시 하기: {}건을 대기열에 넣음", queued);
        }
    }
}
