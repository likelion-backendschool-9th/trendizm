package com.trendizm.backend.item.adapter.in.web.dto;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.item.application.dto.CreateItemCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 추천 아이템 등록. title·description·adDisclosures만 필수다.
 * adDisclosures는 추천한 사람이 직접 고르는 광고 표시 slug 목록이다(ItemAdDisclosure). 예: ["free-product", "affiliate"].
 * "self-paid"(직접 구매)와 "none"(해당 없음)은 하나만 보낸다.
 * imageUrl·linkUrl은 화면에서 링크·이미지로 쓰므로 http(s) 주소만 받는다 (javascript: 같은 주소로 스크립트가 실행되지 않게).
 * 비어 있거나 공백만 있으면 없는 것으로 보고, http·https는 대소문자를 구분하지 않는다 (예: Https://).
 * 글 칸(이름·판매처·태그·설명)은 제어 문자(NULL 문자 등, 줄바꿈·탭 제외)를 받지 않는다(TextPattern.NO_CONTROL).
 * 주소 칸은 URL_OR_BLANK가 공백 없는 문자만 받지만 \S는 제어 문자도 통과시키므로 TextPattern.NO_CONTROL도 함께 건다.
 */
public record CreateItemRequest(
        @NotBlank(message = "아이템 이름을 입력해 주세요.")
        @Size(max = 100, message = "아이템 이름은 100자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "아이템 이름에 쓸 수 없는 문자가 들어 있습니다.")
        String title,

        @Size(max = 100, message = "판매처는 100자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "판매처에 쓸 수 없는 문자가 들어 있습니다.")
        String seller,

        @PositiveOrZero(message = "가격은 0 이상이어야 합니다.")
        Integer price,

        @Size(max = 10, message = "태그는 10개 이하여야 합니다.")
        List<@NotBlank(message = "빈 태그는 넣을 수 없습니다.") @Size(max = 20, message = "태그는 20자 이하여야 합니다.")
             @Pattern(regexp = TextPattern.NO_CONTROL, message = "태그에 쓸 수 없는 문자가 들어 있습니다.") String> tags,

        @NotBlank(message = "설명을 입력해 주세요.")
        @Size(max = 2000, message = "설명은 2000자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "설명에 쓸 수 없는 문자가 들어 있습니다.")
        String description,

        @Size(max = 500, message = "이미지 주소는 500자 이하여야 합니다.")
        @Pattern(regexp = URL_OR_BLANK, flags = Pattern.Flag.CASE_INSENSITIVE, message = "이미지 주소는 http(s)로 시작해야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "이미지 주소에 쓸 수 없는 문자가 들어 있습니다.")
        String imageUrl,

        @Size(max = 500, message = "링크는 500자 이하여야 합니다.")
        @Pattern(regexp = URL_OR_BLANK, flags = Pattern.Flag.CASE_INSENSITIVE, message = "링크는 http(s)로 시작해야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "링크에 쓸 수 없는 문자가 들어 있습니다.")
        String linkUrl,

        @NotEmpty(message = "광고 표시를 골라 주세요.")
        @Size(max = 10, message = "광고 표시는 10개 이하여야 합니다.")
        List<@NotBlank(message = "빈 광고 표시는 넣을 수 없습니다.") String> adDisclosures
) {

    /** 비어 있거나 공백만 있는 값, 또는 공백 없는 http(s) 주소 */
    static final String URL_OR_BLANK = "^\\s*$|^https?://\\S+$";

    /** 없는 광고 표시 slug면 ITEM_INVALID_AD_DISCLOSURE. 함께 고를 수 있는지는 서비스가 본다 */
    public CreateItemCommand toCommand(Long questionId, Long userId) {
        List<ItemAdDisclosure> parsed = adDisclosures.stream()
                .map(slug -> ItemAdDisclosure.fromSlug(slug.strip())
                        .filter(ItemAdDisclosure::isSelectable)
                        .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_AD_DISCLOSURE)))
                .toList();
        return new CreateItemCommand(questionId, userId, title.strip(), blankToNull(seller), price,
                tags == null ? List.of() : tags.stream().map(String::strip).toList(),
                description.strip(), blankToNull(imageUrl), blankToNull(linkUrl), parsed);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
