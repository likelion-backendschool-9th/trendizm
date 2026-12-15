package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.Meme;

/**
 * 지난 답변의 근거로 보여 줄 밈 문서 하나. 공개·경고 문서만 나온다.
 *
 * @param warned 관리자가 경고한 단어인지
 */
public record MemeSourceLinkResponse(
        Long id,
        String word,
        String title,
        String sourceUrl,
        boolean warned
) {

    public static MemeSourceLinkResponse from(Meme meme) {
        return new MemeSourceLinkResponse(meme.getId(), meme.getWord(), meme.getTitle(), meme.getSourceUrl(), meme.isWarned());
    }
}
