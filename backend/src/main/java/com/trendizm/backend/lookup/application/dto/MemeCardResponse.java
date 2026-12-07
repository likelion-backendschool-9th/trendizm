package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.Meme;

/** 밈 문서를 작게 보여 줄 때의 정보(최근 본 밈 등). warned면 화면이 썸네일을 흐리게 한다 */
public record MemeCardResponse(Long id, String word, String title, String thumbnail, boolean warned) {

    public static MemeCardResponse from(Meme meme) {
        return new MemeCardResponse(meme.getId(), meme.getWord(), meme.getTitle(), meme.getThumbnail(), meme.isWarned());
    }
}
