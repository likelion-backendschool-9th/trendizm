package com.trendizm.backend.admin.application.dto;

/**
 * 관리자 트렌드 아이템 관리의 현황. 질문 글 수(전체, 게시 중, 숨김)와 처리 대기 신고가 있는 질문 글 수(accused).
 * 숨기면 그 글의 대기 신고가 닫히므로 accused는 보통 게시 중인 글이다
 */
public record AdminItemsStatsResponse(long total, long visible, long hidden, long accused) {
}
