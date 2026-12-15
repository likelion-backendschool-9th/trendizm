package com.trendizm.backend.chat.application.dto;

import com.trendizm.backend.chat.domain.entity.ChatConversation;
import java.time.LocalDateTime;

/**
 * 대화 목록 한 줄.
 *
 * @param title 첫 질문 앞 30글자(넘으면 "…")
 * @param lastMessageAt 마지막 메시지 시각. 목록은 이 값의 최신순이다
 */
public record ChatConversationsResponse(
        Long id,
        String title,
        LocalDateTime createdAt,
        LocalDateTime lastMessageAt
) {

    public static ChatConversationsResponse from(ChatConversation conversation) {
        return new ChatConversationsResponse(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getCreatedAt(),
                conversation.getLastMessageAt());
    }
}
