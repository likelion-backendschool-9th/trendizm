package com.trendizm.backend.lookup.application.event;

/**
 * 관리자가 문서를 숨기거나 숨김을 풀었다(상태가 실제로 바뀔 때만). 커밋된 뒤 AI 검색용 임베딩을 지우거나 다시 만든다.
 * 작성자 알림(MemeContentModeratedEvent)은 숨길 때만 나가므로 따로 둔다.
 */
public record MemeVisibilityChangedEvent(Long memeId) {
}
