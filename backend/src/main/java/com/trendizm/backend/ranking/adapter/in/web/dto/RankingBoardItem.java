package com.trendizm.backend.ranking.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import com.trendizm.backend.ranking.application.dto.command.RankingLinkDraft;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 편집판 저장(SaveRankingBoardRequest)과 새 수집분(CreateRankingSnapshotRequest)의 순위 한 줄.
 * 예: { "id": 12, "keyword": "두쫀쿠", "links": [ { "id": 100, "title": "...", "url": "https://..." }, { "url": "https://..." } ] }
 * id는 조회 응답(GET /api/admin/rankings)의 순위·링크 id다. 새로 넣은 순위·링크는 id를 빼고 보낸다.
 */
public record RankingBoardItem(
        Long id,

        @NotBlank(message = "키워드를 입력해 주세요.")
        @Size(max = 255, message = "키워드는 255자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "키워드에 쓸 수 없는 문자가 들어 있습니다.")
        @Pattern(regexp = TextPattern.HAS_VISIBLE, message = "키워드를 입력해 주세요.")
        String keyword,

        @NotNull(message = "링크 목록(links)을 보내 주세요. 없으면 빈 목록입니다.")
        List<@NotNull(message = "링크가 비어 있습니다.") @Valid Link> links
) {

    /**
     * 링크 주소: http·https 주소만 받는다(javascript: 같은 주소가 화면의 링크로 들어가지 않게). 공백·제어 문자는 넣을 수 없다.
     * UpdateRankingLinkRequest도 같은 규칙이다
     */
    public static final String URL_PATTERN = "(?i)https?://[^\\s\\p{Cc}]+";

    /**
     * 제목 길이 한도. 저장할 때 255자(코드 포인트)까지 남기고 자른다(TrendRankingLink.TITLE_MAX_LENGTH).
     * 이미 저장된 제목을 그대로 돌려보내도 막히지 않게, 이모지처럼 자바 문자 2개인 글자만으로 255자인 제목(510)까지 받는다
     */
    public static final int TITLE_MAX_CHARS = 510;

    public record Link(
            Long id,

            @Size(max = TITLE_MAX_CHARS, message = "링크 제목이 너무 깁니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "링크 제목에 쓸 수 없는 문자가 들어 있습니다.")
            String title,

            @NotBlank(message = "링크 주소를 입력해 주세요.")
            @Size(max = 500, message = "링크 주소는 500자 이하여야 합니다.")
            @Pattern(regexp = URL_PATTERN, message = "링크 주소는 http:// 또는 https://로 시작하는 주소여야 합니다.")
            String url
    ) {
    }

    public RankingDraft toDraft() {
        return new RankingDraft(id, keyword,
                links.stream().map(link -> new RankingLinkDraft(link.id(), link.title(), link.url())).toList());
    }
}
