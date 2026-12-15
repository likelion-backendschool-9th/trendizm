package com.trendizm.backend.feed.application.dto;

/** 관리자 피드 현황. total은 전체, visible은 공개(PUBLIC), hidden은 숨김(HIDDEN) */
public record AdminFeedsStatsResponse(long total, long visible, long hidden) {
}
