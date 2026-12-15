package com.trendizm.backend.lookup.application.dto;

/**
 * GET /api/activity/me/recent-memes 응답. 서비스가 MemeCardResponse로 만든 뒤 of로 옮긴다.
 * 밈 문서를 작게 보여 줄 때의 정보(최근 본 밈 등). warned면 화면이 썸네일을 흐리게 한다
 */
public record ActivityMeRecentMemesResponse(Long id, String word, String title, String thumbnail, boolean warned) {

    public static ActivityMeRecentMemesResponse of(MemeCardResponse value) {
        return new ActivityMeRecentMemesResponse(value.id(), value.word(), value.title(), value.thumbnail(),
                value.warned());
    }
}
