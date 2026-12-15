package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminMemeResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailRefreshResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesStatsResponse;
import com.trendizm.backend.aianalysis.application.dto.AdminMemesAiBackfillResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import java.util.List;

/** 관리자 밈 등록 관리. 조회는 lookup의 MemeAdminService, AI 판단 보조는 aianalysis가 한다. 숨김·경고는 AdminModerationService */
public interface AdminMemeService {

    /**
     * 조건은 MemeAdminService.getMemes와 같고, status에 ai("AI 확인 필요": AI가 표시했고 아직 확인하지 않은 문서)가 더 있다.
     * 문서마다 AI 표시(있으면)를 붙인다
     */
    PageResponse<AdminMemesResponse> getMemes(String status, String keyword, int page, int size);

    AdminMemesStatsResponse getStats();

    /**
     * 문서의 의견(MemeAdminService.getInterpretations). 지운 의견은 빼고 숨긴 의견은 넣는다.
     * 없거나 작성자가 지운 문서는 MEME_NOT_FOUND. 관리자가 숨긴 문서도 목록을 준다.
     */
    List<AdminMemeInterpretationsResponse> getInterpretations(Long memeId);

    /** "AI 표시 지우기". AI가 표시한 결과가 없으면 AI_ANALYSIS_NOT_FOUND */
    void checkAi(Long memeId, Long adminId);

    /** 기존 문서 AI 검토 채우기. AiAnalysisService.backfillMemes와 같다 */
    AdminMemesAiBackfillResponse backfillAi(Long afterId, int limit);

    /** 출처 제목 변경(MemeAdminService.changeTitle). 목록과 같은 한 줄(AI 표시 포함)을 준다 */
    AdminMemeResponse changeTitle(Long memeId, String title);

    /** 썸네일 지우기(MemeAdminService.removeThumbnail). 목록과 같은 한 줄을 준다 */
    AdminMemeThumbnailResponse removeThumbnail(Long memeId);

    /** 썸네일 다시 받기(MemeAdminService.refreshThumbnail). 목록과 같은 한 줄을 준다 */
    AdminMemeThumbnailRefreshResponse refreshThumbnail(Long memeId);
}
