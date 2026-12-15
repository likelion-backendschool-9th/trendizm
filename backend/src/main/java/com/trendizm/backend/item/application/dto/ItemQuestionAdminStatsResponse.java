package com.trendizm.backend.item.application.dto;

/** 관리자 트렌드 아이템 관리의 질문 글 수: 전체, 게시 중, 숨김 */
public record ItemQuestionAdminStatsResponse(long total, long visible, long hidden) {
}
