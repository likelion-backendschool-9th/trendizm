package com.trendizm.backend.chat.application.dto.command;

/**
 * 챗봇 질문. conversationId가 null이면 새 대화다(답변을 다 받은 뒤에 만든다).
 * requestId는 답변을 정지할 때 이 질문을 가리키는 값이다. null이면 정지를 서버에 알릴 수 없다
 */
public record AskQuestionCommand(Long userId, Long conversationId, String question, String requestId) {
}
