package com.trendizm.backend.chat.application.dto;

import com.trendizm.backend.lookup.application.dto.MemeSourceLinkResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;

/**
 * 답변에 실제로 쓴 근거 문서 하나. 답변을 만들 때는 답변보다 먼저 보내고, 지난 대화를 볼 때는 메시지에 붙인다.
 * 단어·제목·경고는 저장해 두지 않고 볼 때의 문서 값을 쓴다.
 *
 * @param target 근거 대상 종류. 지금은 "memes"만 있다
 * @param similarity 질문과 문서의 유사도(1에 가까울수록 비슷함)
 * @param warned 관리자가 경고한 단어인지(화면에 주의 표시)
 */
public record ChatAnswerSourceResponse(
        String target,
        Long targetId,
        double similarity,
        String word,
        String title,
        String sourceUrl,
        boolean warned
) {

    public static ChatAnswerSourceResponse of(MemeSourceResponse source, double similarity) {
        return new ChatAnswerSourceResponse(MemeSourceResponse.TARGET, source.id(), similarity,
                source.word(), source.title(), source.sourceUrl(), source.warned());
    }

    public static ChatAnswerSourceResponse of(MemeSourceLinkResponse link, double similarity) {
        return new ChatAnswerSourceResponse(MemeSourceResponse.TARGET, link.id(), similarity,
                link.word(), link.title(), link.sourceUrl(), link.warned());
    }
}
