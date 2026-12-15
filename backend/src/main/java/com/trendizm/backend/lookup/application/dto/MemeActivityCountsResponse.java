package com.trendizm.backend.lookup.application.dto;

/** 회원이 밈 검색에 쓴 의견 수와 댓글 수(대댓글 포함). 숨긴 의견은 세고 삭제한 댓글은 세지 않는다 */
public record MemeActivityCountsResponse(long interpretations, long comments) {
}
