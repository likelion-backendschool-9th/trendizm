package com.trendizm.backend.item.application.dto;

/** 회원이 트렌드 아이템에 쓴 질문 글·추천 아이템·댓글 수(대댓글 포함). 숨긴 글은 세고 삭제한 댓글은 세지 않는다 */
public record ItemActivityCountsResponse(long questions, long recommendations, long comments) {
}
