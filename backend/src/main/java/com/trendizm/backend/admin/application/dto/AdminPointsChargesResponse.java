package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자 충전 목록. charges는 목록 페이지다.
 * memberSearchTruncated는 검색어에 걸린 회원이 상한(100명) 이상이라 최근 가입한 100명의 충전만 찾았는지다.
 * 화면은 이때 "검색어를 더 구체적으로" 안내를 보인다(목록 건수만 보면 잘린 줄 모른다).
 */
public record AdminPointsChargesResponse(PageResponse<AdminPointChargeSummaryResponse> charges, boolean memberSearchTruncated) {
}
