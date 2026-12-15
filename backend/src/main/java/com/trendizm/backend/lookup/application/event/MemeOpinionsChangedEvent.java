package com.trendizm.backend.lookup.application.event;

/**
 * 문서의 의견이나 투표가 바뀌었다(의견 추가, 동의·비동의, 투표 변경·취소).
 * 커밋된 뒤 문서의 AI 검색용 임베딩을 다시 만든다(MemeEmbeddingServiceImpl, 신뢰도 상위 의견이 임베딩 텍스트에 들어간다).
 * 새 문서도 첫 의견과 함께 만들어져 이 이벤트가 나가므로, 임베딩은 MemeCreatedEvent 대신 이것만 받는다.
 * 알림용 이벤트(MemeInterpretationAddedEvent·MemeInterpretationVotedEvent)와 따로 둔다. 알림은 동의만 받지만 임베딩은 모든 변화를 받는다.
 */
public record MemeOpinionsChangedEvent(Long memeId) {
}
