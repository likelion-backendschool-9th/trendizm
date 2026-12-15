package com.trendizm.backend.ranking.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.ranking.application.dto.command.RankingCategoryDraft;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 카테고리 편집 모달의 '적용'(관리자). 그 플랫폼의 카테고리(미분류 제외)를 보일 순서대로 모두 보낸다.
 * 예: { "categories": [ { "id": 3, "slug": "challenge", "title": "챌린지" }, { "slug": "k-pop", "title": "케이팝" } ] }
 * id가 있으면 그 카테고리를 고치고, 없으면 새로 만든다. 목록에 없는 기존 카테고리는 지운다.
 * slug는 화면 주소(/ranking/{platform}/{slug})에 들어가서 영문 소문자·숫자·하이픈만 받는다.
 * title은 탭에 보이는 이름이고 순위 CSV의 category 값과 같아야 그 카테고리로 들어간다. 앞뒤 공백은 지운다.
 * 미분류는 목록에 넣지 않는다. 미분류가 없는 플랫폼에 만들려면 createUncategorized를 true로 보낸다(이름은 "미분류"로 정해져 있다).
 * 이미 있으면 그대로 둔다.
 */
public record SaveRankingCategoriesRequest(
        @NotNull(message = "카테고리 목록(categories)을 보내 주세요.")
        List<@NotNull(message = "카테고리가 비어 있습니다.") @Valid Item> categories,

        /** true면 미분류가 없는 플랫폼에 미분류를 만든다. 빼거나 false면 만들지 않는다 */
        Boolean createUncategorized
) {

    public record Item(
            Long id,

            @NotBlank(message = "주소 이름(slug)을 입력해 주세요.")
            @Size(max = 30, message = "주소 이름(slug)은 30자 이하여야 합니다.")
            @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*",
                    message = "주소 이름(slug)은 영문 소문자·숫자와 하이픈(-)만 쓸 수 있습니다. 예: k-pop")
            String slug,

            @NotBlank(message = "카테고리 이름을 입력해 주세요.")
            @Size(max = 30, message = "카테고리 이름은 30자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "카테고리 이름에 쓸 수 없는 문자가 들어 있습니다.")
            @Pattern(regexp = TextPattern.HAS_VISIBLE, message = "카테고리 이름을 입력해 주세요.")
            String title
    ) {
    }

    public boolean shouldCreateUncategorized() {
        return Boolean.TRUE.equals(createUncategorized);
    }

    public List<RankingCategoryDraft> toDrafts() {
        return categories.stream().map(item -> new RankingCategoryDraft(item.id(), item.slug(), item.title())).toList();
    }
}
