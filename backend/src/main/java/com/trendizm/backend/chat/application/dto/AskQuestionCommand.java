package com.trendizm.backend.chat.application.dto;

/** 챗봇 질문. conversationId가 null이면 새 대화다(답변을 다 받은 뒤에 만든다) */
public record AskQuestionCommand(Long userId, Long conversationId, String question) {
}
