package com.trendizm.backend.chat.application.dto;

import com.trendizm.backend.lookup.application.dto.MemeSource;

/**
 * 답변에 실제로 쓴 근거 문서 하나. 답변보다 먼저 화면에 보낸다.
 *
 * @param target 근거 대상 종류. 지금은 "memes"만 있다
 * @param warned 관리자가 경고한 단어인지(화면에 주의 표시)
 */
public record ChatAnswerSource(
        String target,
        Long targetId,
        double similarity,
        String word,
        String title,
        String sourceUrl,
        boolean warned
) {

    public static ChatAnswerSource of(MemeSource source, double similarity) {
        return new ChatAnswerSource(MemeSource.TARGET, source.id(), similarity,
                source.word(), source.title(), source.sourceUrl(), source.warned());
    }
}
