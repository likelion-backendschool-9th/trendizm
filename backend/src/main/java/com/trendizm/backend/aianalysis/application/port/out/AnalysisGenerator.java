package com.trendizm.backend.aianalysis.application.port.out;

import com.trendizm.backend.aianalysis.application.dto.AnalysisVerdict;

/**
 * 생성 AI로 문서가 부적절한지 검토한다. 구현체는 adapter/out/ai/GeminiAnalysisGenerator.
 * 실패하면 한도 초과는 AI_ANALYSIS_RATE_LIMITED, 나머지는 AI_ANALYSIS_FAILED를 던진다.
 * 안전 정책으로 응답이 막히면 예외가 아니라 표시(flagged)된 결과를 준다(막혔다는 것 자체가 신호다)
 */
public interface AnalysisGenerator {

    /** AI 기능 스위치(trendizm.ai.enabled)와 검토 스위치(trendizm.ai-analysis.enabled)가 모두 켜져 있고 API 키가 있는지 */
    boolean isEnabled();

    /** 검토에 쓰는 모델 이름. 모델을 바꾸면 다시 검토한다 */
    String model();

    AnalysisVerdict analyze(String text);
}
