package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.ItemQuestion;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 질문 글 목록의 한 줄. contentPreview는 본문 앞부분(최대 100자)이다.
 * 작성자 닉네임과 개수는 서비스에서 묶음 조회로 채운다: from(question).withAuthor(...).withCounts(...)
 * solved는 질문자가 해결됐다고 표시했는지다.
 * topRecommendations는 추천 아이템 중 "추천해요" 많은 순 최대 5개(같으면 먼저 등록한 순)이고, 항상 잠긴 미리보기다.
 */
public record ItemQuestionSummaryResponse(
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

    static final int PREVIEW_LENGTH = 100;

    public static ItemQuestionSummaryResponse from(ItemQuestion question) {
        return new ItemQuestionSummaryResponse(
                question.getId(),
                ItemCategoryResponse.of(question.getCategory()),
                ItemCategoryResponse.of(question.getSubcategory()),
                question.getTitle(),
                preview(question.getContent()),
                null,
                0,
                0,
                question.getCreatedAt(),
                question.getViewCount(),
                question.isSolved(),
                List.of());
    }

    public ItemQuestionSummaryResponse withAuthor(String authorNickname) {
        return new ItemQuestionSummaryResponse(id, category, subcategory, title, contentPreview,
                authorNickname, commentCount, recommendationCount, createdAt, viewCount, solved, topRecommendations);
    }

    public ItemQuestionSummaryResponse withCounts(long commentCount, long recommendationCount) {
        return new ItemQuestionSummaryResponse(id, category, subcategory, title, contentPreview,
                authorNickname, commentCount, recommendationCount, createdAt, viewCount, solved, topRecommendations);
    }

    public ItemQuestionSummaryResponse withTopRecommendations(List<ItemPreviewResponse> topRecommendations) {
        return new ItemQuestionSummaryResponse(id, category, subcategory, title, contentPreview,
                authorNickname, commentCount, recommendationCount, createdAt, viewCount, solved,
                List.copyOf(topRecommendations));
    }

    private static String preview(String content) {
        // 서로게이트 쌍(이모지 등)을 반으로 자르지 않도록 코드 포인트 기준으로 자른다
        if (content.codePointCount(0, content.length()) <= PREVIEW_LENGTH) {
            return content;
        }
        return content.substring(0, content.offsetByCodePoints(0, PREVIEW_LENGTH));
    }
}
