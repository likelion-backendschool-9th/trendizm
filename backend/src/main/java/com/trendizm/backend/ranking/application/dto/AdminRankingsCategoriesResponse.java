package com.trendizm.backend.ranking.application.dto;

import java.util.List;

/**
 * PUT /api/admin/rankings/categories 응답. 관리자 탭(GET /api/admin/rankings/tabs)과 같은 값이다.
 * 서비스가 RankingsTabsResponse로 만든 뒤 of로 옮긴다.
 * 순위 화면의 플랫폼 탭과 카테고리 탭이다.
 * platforms는 Platform enum 선언 순서로 늘 전체다. categories는 요청한 플랫폼의 카테고리(미분류 제외, sort_order 순이고 번호가 없으면 그 뒤에 id 순)이고,
 * 플랫폼을 주지 않았거나 그 플랫폼에 카테고리가 없으면 빈 목록이다.
 * 순위 조회(GET /api/rankings)의 platform에는 platforms의 slug를, category에는 categories의 slug를 쓴다.
 */
public record AdminRankingsCategoriesResponse(
        List<RankingsTabsResponse.PlatformTab> platforms,
        List<RankingCategoryResponse> categories
) {

    public static AdminRankingsCategoriesResponse of(RankingsTabsResponse value) {
        return new AdminRankingsCategoriesResponse(value.platforms(), value.categories());
    }
}
