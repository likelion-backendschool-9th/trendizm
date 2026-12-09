package com.trendizm.backend.ranking.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 링크 한 줄의 체크 버튼(관리자). 제목과 주소를 함께 보낸다. 제목을 비우거나 빼면 제목이 없는 링크가 된다.
 * 예: { "title": "두쫀쿠 만들기", "url": "https://www.instagram.com/p/Da0E9_oBZM-/" }
 * 규칙은 편집판 저장의 링크(RankingBoardItem.Link)와 같다
 */
public record UpdateRankingLinkRequest(
        @Size(max = RankingBoardItem.TITLE_MAX_CHARS, message = "링크 제목이 너무 깁니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "링크 제목에 쓸 수 없는 문자가 들어 있습니다.")
        String title,

        @NotBlank(message = "링크 주소를 입력해 주세요.")
        @Size(max = 500, message = "링크 주소는 500자 이하여야 합니다.")
        @Pattern(regexp = RankingBoardItem.URL_PATTERN,
                message = "링크 주소는 http:// 또는 https://로 시작하는 주소여야 합니다.")
        String url
) {
}
