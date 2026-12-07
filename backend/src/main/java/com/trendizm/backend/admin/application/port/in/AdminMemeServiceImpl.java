package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.dto.AdminMemeStats;
import com.trendizm.backend.admin.application.dto.AdminMemeSummary;
import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.aianalysis.application.dto.AiAnalysisBackfillResult;
import com.trendizm.backend.aianalysis.application.dto.AiAnalysisResponse;
import com.trendizm.backend.aianalysis.application.port.AiAnalysisService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummary;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMemeServiceImpl implements AdminMemeService {

    /** "AI 확인 필요" 탭의 상태 값 */
    private static final String AI = "ai";

    private final MemeAdminService memeAdminService;
    private final AiAnalysisService aiAnalysisService;

    /** ai면 aianalysis가 고른 문서 id(확인할 문서라 많지 않다)를 먼저 받아 그 문서만 가져온다. 그 밖은 lookup이 거른다 */
    @Override
    public PageResponse<AdminMemeSummary> getMemes(String status, String keyword, int page, int size) {
        PageResponse<MemeAdminSummary> memes = AI.equals(status == null ? null : status.strip().toLowerCase(Locale.ROOT))
                ? memeAdminService.getMemesIn(aiAnalysisService.getMemeIdsToCheck(), keyword, page, size)
                : memeAdminService.getMemes(status, keyword, page, size);
        List<Long> ids = memes.content().stream().map(MemeAdminSummary::id).toList();
        Map<Long, AiAnalysisResponse> analyses = aiAnalysisService.getMemeResults(ids);
        List<AdminMemeSummary> content = memes.content().stream()
                .map(meme -> AdminMemeSummary.of(meme, analyses.get(meme.id())))
                .toList();
        return new PageResponse<>(content, memes.page(), memes.size(), memes.totalElements(), memes.totalPages(),
                memes.hasNext());
    }

    @Override
    public AdminMemeStats getStats() {
        return AdminMemeStats.of(memeAdminService.getStats(), aiAnalysisService.countMemesToCheck());
    }

    @Override
    @Transactional
    public void checkAi(Long memeId, Long adminId) {
        aiAnalysisService.checkMeme(memeId, adminId);
    }

    /** 대기열에 넣기만 해서 트랜잭션이 필요 없다(aianalysis가 NOT_SUPPORTED로 돈다) */
    @Override
    public AiAnalysisBackfillResult backfillAi(Long afterId, int limit) {
        return aiAnalysisService.backfillMemes(afterId, limit);
    }
}
