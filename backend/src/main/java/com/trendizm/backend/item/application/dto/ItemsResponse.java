package com.trendizm.backend.item.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 질문 글 목록(GET /api/items)의 한 줄. contentPreview는 본문 앞부분(최대 100자)이다.
 * 저장 목록(save)도 같은 값을 ItemQuestionSummaryResponse로 받아서, 서비스가 그 값을 만든 뒤 of로 옮긴다.
 * solved는 질문자가 해결됐다고 표시했는지다.
 * topRecommendations는 추천 아이템 중 "추천해요" 많은 순 최대 5개(같으면 먼저 등록한 순)이고, 항상 잠긴 미리보기다.
 */
public record ItemsResponse(
        Long id,
        ItemCategoryResponse category,
        ItemCategoryResponse subcategory,
        String title,
        String contentPreview,
        String authorNickname,
        long commentCount,
        long recommendationCount,
        LocalDateTime createdAt,
        int viewCount,
        boolean solved,
        List<ItemPreviewResponse> topRecommendations
) {

    public static ItemsResponse of(ItemQuestionSummaryResponse summary) {
        return new ItemsResponse(summary.id(), summary.category(), summary.subcategory(), summary.title(),
                summary.contentPreview(), summary.authorNickname(), summary.commentCount(),
                summary.recommendationCount(), summary.createdAt(), summary.viewCount(), summary.solved(),
                summary.topRecommendations());
    }

    /** 질문 등록(POST /api/items) 응답. 질문 조회(GET /api/items/{itemId})와 같은 값이다 */
    public record Create(
            Long id,
            ItemCategoryResponse category,
            ItemCategoryResponse subcategory,
            String title,
            String content,
            String authorNickname,
            boolean mine,
            boolean accusedByMe,
            long commentCount,
            long recommendationCount,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            int viewCount,
            ItemQuestionConditionsResponse conditions,
            boolean solved,
            long curiousCount,
            boolean curiousByMe,
            boolean authorBlocked
    ) {

        public static Create of(ItemResponse value) {
            return new Create(value.id(), value.category(), value.subcategory(), value.title(), value.content(),
                    value.authorNickname(), value.mine(), value.accusedByMe(), value.commentCount(),
                    value.recommendationCount(), value.createdAt(), value.updatedAt(), value.viewCount(),
                    value.conditions(), value.solved(), value.curiousCount(), value.curiousByMe(),
                    value.authorBlocked());
        }
    }
}
