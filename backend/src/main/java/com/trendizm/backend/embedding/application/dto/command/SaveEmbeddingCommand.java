package com.trendizm.backend.embedding.application.dto.command;

/**
 * 임베딩 저장. target은 대상 엔티티의 테이블 이름 상수(예: Meme.TABLE_NAME)를 넘긴다. 손으로 문자열을 쓰지 않는다.
 * text는 검색에 쓰일 글이다(밈이면 단어·제목·신뢰도 상위 의견). 너무 길면 앞부분만 임베딩한다.
 */
public record SaveEmbeddingCommand(String target, Long targetId, String text) {
}
