package com.trendizm.backend.lookup.application.dto;

/**
 * 문서의 의견이나 투표가 바뀌었다(의견 추가, 동의·비동의, 투표 변경·취소).
 * 지금은 받는 곳이 없다. RAG 챗봇(#65)에서 커밋된 뒤 문서 임베딩을 다시 만드는 데 쓴다(신뢰도 상위 의견이 임베딩 텍스트에 들어간다).
 * 알림용 이벤트(MemeInterpretationAddedEvent·MemeInterpretationVotedEvent)와 따로 둔다. 알림은 동의만 받지만 임베딩은 모든 변화를 받는다.
 */
public record MemeOpinionsChangedEvent(Long memeId) {
}
