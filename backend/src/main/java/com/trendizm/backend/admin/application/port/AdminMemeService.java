package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminMemeStats;
import com.trendizm.backend.admin.application.dto.AdminMemeSummary;
import com.trendizm.backend.aianalysis.application.dto.AiAnalysisBackfillResult;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummary;
import com.trendizm.backend.lookup.application.dto.MemeThumbnailRefreshResult;

/** 관리자 밈 등록 관리. 조회는 lookup의 MemeAdminService, AI 판단 보조는 aianalysis가 한다. 숨김·경고는 AdminModerationService */
public interface AdminMemeService {

    /**
     * 조건은 MemeAdminService.getMemes와 같고, status에 ai("AI 확인 필요": AI가 표시했고 아직 확인하지 않은 문서)가 더 있다.
     * 문서마다 AI 표시(있으면)를 붙인다
     */
    PageResponse<AdminMemeSummary> getMemes(String status, String keyword, int page, int size);

    AdminMemeStats getStats();

    /** "AI 표시 지우기". AI가 표시한 결과가 없으면 AI_ANALYSIS_NOT_FOUND */
    void checkAi(Long memeId, Long adminId);

    /** 기존 문서 AI 검토 채우기. AiAnalysisService.backfillMemes와 같다 */
    AiAnalysisBackfillResult backfillAi(Long afterId, int limit);

    /** 출처 제목 변경. MemeAdminService.changeTitle과 같다 */
    MemeAdminSummary changeTitle(Long memeId, String title);

    /** 썸네일 지우기. MemeAdminService.removeThumbnail과 같다 */
    MemeAdminSummary removeThumbnail(Long memeId);

    /** 썸네일 다시 받기. MemeAdminService.refreshThumbnail과 같다 */
    MemeThumbnailRefreshResult refreshThumbnail(Long memeId);
}
