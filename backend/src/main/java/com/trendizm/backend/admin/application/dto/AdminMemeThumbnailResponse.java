package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.aianalysis.application.dto.AiAnalysisResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummaryResponse;
import java.time.LocalDateTime;

/**
 * DELETE /api/admin/memes/{memeId}/thumbnail 응답. 목록(GET /api/admin/memes)의 한 줄과 같은 모양이다.
 * 관리자 밈 등록 관리의 문서 하나. lookup의 MemeAdminSummaryResponse에 AI 판단 보조 결과(ai)를 붙인다.
 * ai는 AI가 표시했고 관리자가 아직 확인하지 않았을 때만 있다(없으면 null). 나머지 칸은 MemeAdminSummaryResponse와 같다
 */
public record AdminMemeThumbnailResponse(
        Long id,
        String word,
        String title,
        String sourceUrl,
        String thumbnail,
        String status,
        long interpretationCount,
        LocalDateTime createdAt,
        AiFlag ai
) {

    /** AI 표시. reason은 신고 사유 slug, reasonLabel은 화면 이름(예: 혐오·비하), explanation은 AI가 준 이유 */
    public record AiFlag(String reason, String reasonLabel, String explanation) {

        static AiFlag of(AiAnalysisResponse analysis) {
            return analysis == null || !analysis.needsCheck() ? null
                    : new AiFlag(analysis.reason(), analysis.reasonLabel(), analysis.explanation());
        }
    }

    public static AdminMemeThumbnailResponse of(MemeAdminSummaryResponse meme, AiAnalysisResponse analysis) {
        return new AdminMemeThumbnailResponse(meme.id(), meme.word(), meme.title(), meme.sourceUrl(), meme.thumbnail(),
                meme.status(), meme.interpretationCount(), meme.createdAt(), AiFlag.of(analysis));
    }
}
