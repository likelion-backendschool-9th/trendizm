package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.adapter.in.web.dto.ChangeMemeTitleRequest;
import com.trendizm.backend.admin.application.dto.AdminMemeResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesResponse;
import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.admin.application.dto.AdminMemesStatsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailRefreshResponse;
import com.trendizm.backend.aianalysis.application.dto.AdminMemesAiBackfillResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 밈 등록 관리의 조회와 AI 판단 보조(#60 4번). /api/admin/**은 ADMIN만 쓸 수 있다.
 * 숨기기·숨김 해제는 PUT /api/admin/moderation/memes/{id}/visibility (AdminModerationController).
 * 숨기거나 단어에 경고를 걸면 그 문서의 AI 표시는 확인한 것으로 처리된다
 */
@RestController
@RequestMapping("/api/admin/memes")
@RequiredArgsConstructor
public class AdminMemeController {

    private final AdminMemeService memeService;

    /**
     * 문서 목록(최신순, 숨긴 문서 포함). status는 all(기본), visible(공개 중, 경고 문서 포함), hidden(숨김),
     * ai(AI 확인 필요: AI가 표시했고 아직 확인하지 않은 문서). 문서마다 AI 표시(ai, 없으면 null)가 붙는다.
     * q는 단어나 원문 URL에서 찾을 글자. 예: GET /api/admin/memes?status=hidden&amp;q=억까&amp;page=0&amp;size=20
     */
    @GetMapping
    public PageResponse<AdminMemesResponse> getMemes(
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(required = false)
            @Size(max = 500, message = "검색어는 500자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return memeService.getMemes(status, q, page, size);
    }

    /**
     * 고른 문서의 의견. 지운 의견은 빼고 숨긴 의견은 넣는다. 신뢰도순으로 최대 50개.
     * 없거나 작성자가 지운 문서는 404. 관리자가 숨긴 문서도 준다.
     * 예: GET /api/admin/memes/3/interpretations
     */
    @GetMapping("/{memeId}/interpretations")
    public List<AdminMemeInterpretationsResponse> getInterpretations(@PathVariable Long memeId) {
        return memeService.getInterpretations(memeId);
    }

    /** 문서 수: 전체, 공개 중(경고 문서 포함), 숨김, AI 확인 필요 */
    @GetMapping("/stats")
    public AdminMemesStatsResponse getStats() {
        return memeService.getStats();
    }

    /** "AI 표시 지우기": AI가 표시했지만 문제가 없다고 확인한다. 예: PUT /api/admin/memes/3/ai-check */
    @PutMapping("/{memeId}/ai-check")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkAi(@PathVariable Long memeId, @AuthenticationPrincipal(expression = "id") Long adminId) {
        memeService.checkAi(memeId, adminId);
    }

    /**
     * 기존 문서 AI 검토 채우기. afterId보다 큰 공개 문서를 limit개(1~100)씩 검토 대기열에 넣는다(이미 검토한 문서는 뺀다).
     * 실제 검토는 하루 몫(기본 50번) 안에서 하고 남으면 새벽에 이어서 한다. 응답의 nextAfterId로 다시 부르면 이어서 넣는다.
     * 예: POST /api/admin/memes/ai-backfill?afterId=0&amp;limit=100
     */
    @PostMapping("/ai-backfill")
    public AdminMemesAiBackfillResponse backfillAi(
            @RequestParam(required = false) @Min(value = 0, message = "afterId는 0 이상이어야 합니다.") Long afterId,
            @RequestParam(defaultValue = "100")
            @Min(value = 1, message = "limit은 1 이상이어야 합니다.")
            @Max(value = 100, message = "limit은 100 이하여야 합니다.") int limit) {
        return memeService.backfillAi(afterId, limit);
    }

    /** 출처 제목 변경. 비우면 제목 없음. 단어와 출처 주소는 바꾸지 않는다. 예: PATCH /api/admin/memes/3 */
    @PatchMapping("/{memeId}")
    public AdminMemeResponse changeTitle(@PathVariable Long memeId, @Valid @RequestBody ChangeMemeTitleRequest request) {
        return memeService.changeTitle(memeId, request.title());
    }

    /** 썸네일 지우기. 이미 없으면 그대로 둔다. 예: DELETE /api/admin/memes/3/thumbnail */
    @DeleteMapping("/{memeId}/thumbnail")
    public AdminMemeThumbnailResponse removeThumbnail(@PathVariable Long memeId) {
        return memeService.removeThumbnail(memeId);
    }

    /**
     * 출처에서 썸네일을 다시 받는다. 요청이 끝날 때까지 기다린다.
     * 못 받으면 found는 false이고 기존 썸네일은 그대로다. 예: POST /api/admin/memes/3/thumbnail/refresh
     */
    @PostMapping("/{memeId}/thumbnail/refresh")
    public AdminMemeThumbnailRefreshResponse refreshThumbnail(@PathVariable Long memeId) {
        return memeService.refreshThumbnail(memeId);
    }
}
