package com.trendizm.backend.chat.application.dto;

/**
 * 답변을 끝까지 만들고 저장한 결과.
 *
 * @param conversationId 저장한 대화. 새 대화였으면 이때 만들어진 id
 * @param title 대화 제목(첫 질문 앞 30글자)
 * @param grounded 등록된 문서를 근거로 했는지. false면 화면에 "근거 없음"을 보인다
 */
public record ChatAnswerResponse(
        Long conversationId,
        String title,
        Long questionId,
        Long answerId,
        boolean grounded
) {
}
