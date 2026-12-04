package com.trendizm.backend.ranking.application.dto;

/**
 * 카테고리 편집 '적용'(RankingService.saveCategories)의 한 줄. id가 있으면 그 카테고리를 고치고, null이면 새로 만든다.
 * 엔티티 하나로 만드는 응답이 아니라서 이름을 Response로 끝내지 않는다
 */
public record RankingCategoryDraft(Long id, String slug, String title) {
}
