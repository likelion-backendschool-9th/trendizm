package com.trendizm.backend.chat.application.dto;

import com.trendizm.backend.chat.domain.entity.ChatMessageSource;

/**
 * 답변이 근거로 쓴 문서 하나. 화면이 target·targetId로 문서 주소를 만든다.
 *
 * @param target 근거 대상 종류(테이블 이름). 지금은 "memes"(밈 문서)만 있다
 * @param similarity 질문과 문서의 유사도(1에 가까울수록 비슷함)
 */
public record ChatSourceResponse(
        String target,
        Long targetId,
        double similarity
) {

    public static ChatSourceResponse from(ChatMessageSource source) {
        return new ChatSourceResponse(source.getTarget(), source.getTargetId(), source.getSimilarity());
    }
}
