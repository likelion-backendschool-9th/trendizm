package com.trendizm.backend.lookup.application.event;

/**
 * 관리자가 문서의 출처 제목을 바꿨다.
 * 커밋된 뒤 문서의 AI 검색용 임베딩을 다시 만든다(MemeEmbeddingServiceImpl, 제목이 임베딩 텍스트에 들어간다).
 * MemeOpinionsChangedEvent를 쓰지 않는 이유: 그 이벤트는 AI 판단 보조도 받아 Gemini 검토를 다시 돌린다. 검토는 제목을 쓰지 않는다.
 */
public record MemeTitleChangedEvent(Long memeId) {
}
