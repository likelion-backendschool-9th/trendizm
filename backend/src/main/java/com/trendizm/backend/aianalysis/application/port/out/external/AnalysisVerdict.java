package com.trendizm.backend.aianalysis.application.port.out.external;

/**
 * 생성 AI의 검토 결과(AnalysisGenerator가 준다).
 * reason은 신고 사유 slug(sexual, hate, ad, false_info, etc)이고 flagged일 때만 의미가 있다. safety는 Gemini safetyRatings 원문(JSON)
 */
public record AnalysisVerdict(boolean flagged, String reason, String explanation, String safety) {
}
