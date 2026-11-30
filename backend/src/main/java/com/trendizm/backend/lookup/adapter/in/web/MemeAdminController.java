package com.trendizm.backend.lookup.adapter.in.web;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.adapter.in.web.dto.ChangeVisibilityRequest;
import com.trendizm.backend.lookup.adapter.in.web.dto.ChangeWordStatusRequest;
import com.trendizm.backend.lookup.adapter.in.web.dto.DeleteCommentRequest;
import com.trendizm.backend.lookup.application.dto.MemeAccuseSummary;
import com.trendizm.backend.lookup.application.dto.MemeEmbeddingBackfillResult;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 밈 단어·문서·의견·댓글 관리 (관리자). /api/admin/**은 ADMIN만 쓸 수 있다 (auth/adapter/out/security/SecurityConfig).
 * 처리하면 그 대상의 처리 대기 신고가 닫힌다. 관리자 대시보드(12.x)를 만들 때 admin 패키지로 옮길 수 있다.
 */
@RestController
@RequestMapping("/api/admin/lookup")
@RequiredArgsConstructor
public class MemeAdminController {

    private final MemeModerationService moderationService;
    private final MemeEmbeddingService embeddingService;

    /** 댓글·대댓글 삭제. 화면에는 "삭제된 댓글"로 남는다. 예: DELETE /api/admin/lookup/comments/9 { "reason": "hate" } */
    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable Long commentId, @Valid @RequestBody DeleteCommentRequest request) {
        moderationService.deleteComment(commentId, request.reason());
    }

    /** 의견 숨기기·숨김 해제. 예: PUT /api/admin/lookup/interpretations/3/visibility { "hidden": true, "reason": "hate" } */
    @PutMapping("/interpretations/{interpretationId}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeInterpretationVisibility(@PathVariable Long interpretationId,
                                               @Valid @RequestBody ChangeVisibilityRequest request) {
        moderationService.changeInterpretationVisibility(interpretationId, request.hidden(), request.reason());
    }

    /** 단어 경고 걸기·풀기. 예: PUT /api/admin/lookup/words/status { "word": "알잘딱깔센", "status": "warned" } */
    @PutMapping("/words/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeWordStatus(@Valid @RequestBody ChangeWordStatusRequest request) {
        moderationService.changeWordStatus(request.word(), request.status());
    }

    /** 문서 하나 숨기기·숨김 해제. 예: PUT /api/admin/lookup/memes/3/visibility { "hidden": true, "reason": "ad" } */
    @PutMapping("/memes/{memeId}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeMemeVisibility(@PathVariable Long memeId, @Valid @RequestBody ChangeVisibilityRequest request) {
        moderationService.changeMemeVisibility(memeId, request.hidden(), request.reason());
    }

    /**
     * 신고 목록. 처리 대기 신고가 많은 순. 예: GET /api/admin/lookup/accuses?type=comments&amp;page=0&amp;size=20
     * type은 memes, interpretations, comments(대댓글 포함) 중 하나
     */
    @GetMapping("/accuses")
    public PageResponse<MemeAccuseSummary> getAccusedTargets(
            @RequestParam String type,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page는 0 이상이어야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return moderationService.getAccusedTargets(type, page, size);
    }

    /** 대상 하나의 처리 대기 신고. 예: GET /api/admin/lookup/accuses/memes/3 */
    @GetMapping("/accuses/{type}/{targetId}")
    public List<AccuseDetailResponse> getOpenAccuses(@PathVariable String type, @PathVariable Long targetId) {
        return moderationService.getOpenAccuses(type, targetId);
    }

    /** 신고 기각. 대상은 그대로 두고 대기 신고만 닫는다. 예: POST /api/admin/lookup/accuses/memes/3/dismiss */
    @PostMapping("/accuses/{type}/{targetId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismissAccuses(@PathVariable String type, @PathVariable Long targetId) {
        moderationService.dismissAccuses(type, targetId);
    }

    /**
     * 기존 문서 AI 검색용 임베딩 채우기. id가 afterId보다 큰 공개·경고 문서를 최대 limit개 처리하고,
     * 응답의 nextAfterId를 다음 요청의 afterId로 넘긴다(null이면 끝). 예: POST /api/admin/lookup/embeddings/backfill?afterId=0&amp;limit=50
     * AI 기능이 꺼져 있으면 503 MEME_EMBEDDING_DISABLED. 부하 테스트 데이터처럼 문서가 많을 때는 Gemini 호출 수(비용)에 주의한다
     */
    @PostMapping("/embeddings/backfill")
    public MemeEmbeddingBackfillResult backfillEmbeddings(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "afterId는 0 이상이어야 합니다.") Long afterId,
            @RequestParam(defaultValue = "50")
            @Min(value = 1, message = "limit는 1 이상이어야 합니다.")
            @Max(value = 100, message = "limit는 100 이하여야 합니다.") int limit) {
        return embeddingService.backfill(afterId, limit);
    }
}
