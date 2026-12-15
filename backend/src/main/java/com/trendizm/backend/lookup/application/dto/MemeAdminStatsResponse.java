package com.trendizm.backend.lookup.application.dto;

/** 관리자 밈 등록 관리의 문서 수. visible은 사용자에게 보이는 문서(공개·경고), hidden은 숨긴 문서다. total은 둘의 합 */
public record MemeAdminStatsResponse(long total, long visible, long hidden) {
}
