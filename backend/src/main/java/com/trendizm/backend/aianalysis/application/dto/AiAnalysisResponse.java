package com.trendizm.backend.aianalysis.application.dto;

import com.trendizm.backend.aianalysis.domain.entity.AiAnalysis;
import java.time.LocalDateTime;

/**
 * 문서 하나의 AI 검토 결과(관리자용).
 * - status: pending(아직 결과 없음), done, failed
 * - needsCheck: AI가 표시했고 관리자가 아직 확인하지 않음("AI 확인 필요")
 * - reason·reasonLabel·explanation: 표시됐을 때만. reason은 신고 사유와 같은 slug(sexual, hate, ad, false_info, etc)
 */
public record AiAnalysisResponse(
        Long targetId,
        String status,
        boolean flagged,
        boolean needsCheck,
        String reason,
        String reasonLabel,
        String explanation,
        LocalDateTime analyzedAt
) {

    public static AiAnalysisResponse from(AiAnalysis analysis) {
        return new AiAnalysisResponse(analysis.getTargetId(), analysis.getStatus().name().toLowerCase(),
                analysis.isFlagged(), analysis.needsCheck(),
                analysis.getReason() == null ? null : analysis.getReason().slug(),
                analysis.getReason() == null ? null : analysis.getReason().getLabel(),
                analysis.getExplanation(), analysis.getAnalyzedAt());
    }
}
