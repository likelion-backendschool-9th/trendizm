package com.trendizm.backend.chat.adapter.in.web.dto;

import com.trendizm.backend.chat.application.dto.command.AskQuestionCommand;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 챗봇 질문. 예: { "conversationId": 3, "question": "그거 어디서 나왔어?" }
 * conversationId가 없으면 새 대화로 시작한다.
 * requestId는 화면이 질문마다 새로 만드는 값(16진수 32자)이고, 답변을 정지할 때 쓴다. 없어도 질문할 수 있다.
 */
public record AskQuestionRequest(
        @Min(value = 1, message = "conversationId는 1 이상이어야 합니다.")
        Long conversationId,

        @NotNull(message = "질문을 입력해 주세요.")
        @Size(max = 500, message = "질문은 500자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "질문에 쓸 수 없는 문자가 들어 있습니다.")
        @Pattern(regexp = TextPattern.HAS_VISIBLE, message = "질문을 입력해 주세요.")
        String question,

        @Pattern(regexp = REQUEST_ID, message = "requestId는 16진수 32자여야 합니다.")
        String requestId
) {

    public static final String REQUEST_ID = "[0-9a-f]{32}";

    public AskQuestionCommand toCommand(Long userId) {
        return new AskQuestionCommand(userId, conversationId, question.strip(), requestId);
    }
}
