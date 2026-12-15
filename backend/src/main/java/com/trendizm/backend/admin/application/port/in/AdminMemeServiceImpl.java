package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.dto.AdminMemeResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesStatsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeSummaryResponse;
import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.aianalysis.application.dto.AdminMemesAiBackfillResponse;
import com.trendizm.backend.aianalysis.application.dto.AiAnalysisResponse;
import com.trendizm.backend.aianalysis.application.port.AiAnalysisService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailRefreshResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummaryResponse;
import com.trendizm.backend.lookup.application.dto.MemeThumbnailRefreshResponse;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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
    public PageResponse<AdminMemesResponse> getMemes(String status, String keyword, int page, int size) {
        PageResponse<MemeAdminSummaryResponse> memes = AI.equals(status == null ? null : status.strip().toLowerCase(Locale.ROOT))
                ? memeAdminService.getMemesIn(aiAnalysisService.getMemeIdsToCheck(), keyword, page, size)
                : memeAdminService.getMemes(status, keyword, page, size);
        List<Long> ids = memes.content().stream().map(MemeAdminSummaryResponse::id).toList();
        Map<Long, AiAnalysisResponse> analyses = aiAnalysisService.getMemeResults(ids);
        List<AdminMemesResponse> content = memes.content().stream()
                .map(meme -> AdminMemesResponse.of(meme, analyses.get(meme.id())))
                .toList();
        return new PageResponse<>(content, memes.page(), memes.size(), memes.totalElements(), memes.totalPages(),
                memes.hasNext());
    }

    @Override
    public List<AdminMemeInterpretationsResponse> getInterpretations(Long memeId) {
        return memeAdminService.getInterpretations(memeId);
    }

    /**
     * "AI 확인 필요" 수는 목록과 같은 기준(getMemesIn: 지운 문서 제외)으로 센다. 그래야 탭의 수와 목록 행 수가 늘 같다(#203 리뷰).
     * 표시된 미확인 문서는 하루 검토 수만큼만 생겨 많지 않다
     */
    @Override
    public AdminMemesStatsResponse getStats() {
        long aiToCheck = memeAdminService.getMemesIn(aiAnalysisService.getMemeIdsToCheck(), null, 0, 1).totalElements();
        return AdminMemesStatsResponse.of(memeAdminService.getStats(), aiToCheck);
    }

    @Override
    @Transactional
    public void checkAi(Long memeId, Long adminId) {
        aiAnalysisService.checkMeme(memeId, adminId);
    }

    /** 대기열에 넣기만 해서 트랜잭션이 필요 없다(aianalysis가 NOT_SUPPORTED로 돈다) */
    @Override
    public AdminMemesAiBackfillResponse backfillAi(Long afterId, int limit) {
        return aiAnalysisService.backfillMemes(afterId, limit);
    }

    @Override
    @Transactional
    public AdminMemeResponse changeTitle(Long memeId, String title) {
        MemeAdminSummaryResponse meme = memeAdminService.changeTitle(memeId, title);
        return AdminMemeResponse.of(meme, analysisOf(meme));
    }

    @Override
    @Transactional
    public AdminMemeThumbnailResponse removeThumbnail(Long memeId) {
        MemeAdminSummaryResponse meme = memeAdminService.removeThumbnail(memeId);
        return AdminMemeThumbnailResponse.of(meme, analysisOf(meme));
    }

    /** 이미지를 받는 동안 트랜잭션을 열어 두지 않는다. lookup이 밖에서 받고, 기록만 짧게 한다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminMemeThumbnailRefreshResponse refreshThumbnail(Long memeId) {
        MemeThumbnailRefreshResponse result = memeAdminService.refreshThumbnail(memeId);
        return new AdminMemeThumbnailRefreshResponse(result.found(),
                AdminMemeSummaryResponse.of(result.meme(), analysisOf(result.meme())));
    }

    /** 목록(getMemes)과 같은 한 줄을 만들 AI 판단 결과. 화면이 목록의 그 줄을 그대로 바꿔 끼울 수 있게 AI 표시도 붙인다 */
    private AiAnalysisResponse analysisOf(MemeAdminSummaryResponse meme) {
        return aiAnalysisService.getMemeResults(List.of(meme.id())).get(meme.id());
    }
}
