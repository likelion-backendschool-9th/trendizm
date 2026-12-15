package com.trendizm.backend.ranking.application.dto.command;

/**
 * 카테고리 편집 '적용'(RankingService.saveCategories)의 한 줄. id가 있으면 그 카테고리를 고치고, null이면 새로 만든다.
 * API 응답이 아니라 서비스에 넘기는 입력값이라 이름을 Response로 끝내지 않고 dto/command에 둔다
 */
public record RankingCategoryDraft(Long id, String slug, String title) {
}
