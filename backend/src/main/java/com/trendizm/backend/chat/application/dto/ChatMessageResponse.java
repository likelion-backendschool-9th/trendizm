package com.trendizm.backend.chat.application.dto;

import com.trendizm.backend.chat.domain.entity.ChatMessage;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 대화 안의 메시지 하나.
 *
 * @param role "user"(질문) 또는 "assistant"(답변)
 * @param grounded 답변이 등록된 문서를 근거로 했는지. false인 답변은 화면에 "근거 없음"을 보인다. 질문은 항상 false
 * @param sources 답변의 근거 문서(유사도 높은 순). 그사이 숨긴 문서는 빠진다. 질문과 근거 없는 답변은 빈 목록
 */
public record ChatMessageResponse(
        Long id,
        String role,
        String content,
        boolean grounded,
        LocalDateTime createdAt,
        List<ChatAnswerSourceResponse> sources
) {

    /** 근거는 다른 테이블이라 빈 목록으로 만들고, 서비스가 withSources로 채운다 */
    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getRole().slug(),
                message.getContent(),
                message.isGrounded(),
                message.getCreatedAt(),
                List.of());
    }

    public ChatMessageResponse withSources(List<ChatAnswerSourceResponse> sources) {
        return new ChatMessageResponse(id, role, content, grounded, createdAt, List.copyOf(sources));
    }
}
