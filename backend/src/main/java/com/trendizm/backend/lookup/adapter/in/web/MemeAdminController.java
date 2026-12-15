package com.trendizm.backend.lookup.adapter.in.web;

import com.trendizm.backend.lookup.application.dto.AdminLookupEmbeddingsBackfillResponse;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 밈 임베딩 채우기 (관리자, 배포 작업용. docs/deploy.md). /api/admin/**은 ADMIN만 쓸 수 있다.
 * 신고 내역과 숨김·경고·삭제는 admin 패키지(AdminAccuseController, AdminModerationController)에 있다.
 */
@RestController
@RequestMapping("/api/admin/lookup")
@RequiredArgsConstructor
public class MemeAdminController {

    private final MemeEmbeddingService embeddingService;

    /**
     * 기존 문서 AI 검색용 임베딩 채우기. id가 afterId보다 큰 공개·경고 문서를 최대 limit개 처리하고,
     * 응답의 nextAfterId를 다음 요청의 afterId로 넘긴다(null이면 끝). 예: POST /api/admin/lookup/embeddings/backfill?afterId=0&amp;limit=50
     * AI 기능이 꺼져 있으면 503 MEME_EMBEDDING_DISABLED. 부하 테스트 데이터처럼 문서가 많을 때는 Gemini 호출 수(비용)에 주의한다
     */
    @PostMapping("/embeddings/backfill")
    public AdminLookupEmbeddingsBackfillResponse backfillEmbeddings(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "afterId는 0 이상이어야 합니다.") Long afterId,
            @RequestParam(defaultValue = "50")
            @Min(value = 1, message = "limit는 1 이상이어야 합니다.")
            @Max(value = 100, message = "limit는 100 이하여야 합니다.") int limit) {
        return embeddingService.backfill(afterId, limit);
    }
}
