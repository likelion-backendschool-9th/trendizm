package com.trendizm.backend.chat.application.dto;

import java.util.List;

/**
 * 대화 메시지 한 묶음(최근 것부터 끊어 읽기).
 *
 * @param messages 쓴 순서대로(오래된 것 → 최신). 화면은 그대로 위에서 아래로 그린다
 * @param hasMore 이보다 먼저 쓴 메시지가 더 있는지. true면 messages의 첫 메시지 id를 다음 요청의 before로 넘긴다
 */
public record ChatConversationMessagesResponse(
        List<ChatMessageResponse> messages,
        boolean hasMore
) {
}
