package com.trendizm.backend.aianalysis.application.port;

import com.trendizm.backend.aianalysis.application.dto.AiAnalysisBackfillResult;
import com.trendizm.backend.aianalysis.application.dto.AiAnalysisResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * AI 판단 보조(#60 4번, in 포트). 밈 문서의 의견이 바뀌면 AI가 부적절한지 검토해 표시만 하고, 경고·숨김은 관리자가 정한다.
 * 호출 방향은 aianalysis → lookup(검토할 글), aianalysis → chat(서버 전체 AI 호출 수)이고, 관리자 API(admin)가 이 포트를 부른다
 */
public interface AiAnalysisService {

    /** AI가 표시했고 관리자가 아직 확인하지 않은 밈 문서 id("AI 확인 필요") */
    List<Long> getMemeIdsToCheck();

    /** "AI 확인 필요" 밈 문서 수 */
    long countMemesToCheck();

    /** 밈 문서별 검토 결과. 검토한 적 없는 문서는 결과에 없다 */
    Map<Long, AiAnalysisResponse> getMemeResults(Collection<Long> memeIds);

    /** 관리자가 "AI 표시 지우기"를 눌렀다. AI가 표시한 결과가 없으면 AI_ANALYSIS_NOT_FOUND */
    void checkMeme(Long memeId, Long adminId);

    /** 관리자가 문서를 숨기거나 단어에 경고를 걸었다. AI가 표시한 문서면 확인한 것으로 본다(없으면 아무것도 하지 않는다) */
    void checkMemeByModeration(Long memeId);

    /**
     * 기존 문서 검토 채우기(관리자). afterId보다 큰 공개·경고 문서를 id 순으로 최대 limit개(1~100) 검토 대기열에 넣는다.
     * 이미 검토한 문서는 넣지 않는다. 실제 검토는 하루 몫 안에서 하고 남으면 새벽에 이어서 한다.
     * AI 기능이 꺼져 있으면 AI_ANALYSIS_DISABLED
     */
    AiAnalysisBackfillResult backfillMemes(Long afterId, int limit);

    /** 대기·실패로 남은 검토를 하루 몫만큼 다시 대기열에 넣고 넣은 수를 준다(새벽 스케줄러) */
    int retryPending();
}
