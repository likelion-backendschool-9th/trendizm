package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.util.List;

/** 추천 아이템 등록. adDisclosure는 추천한 사람이 고른 광고 표시(필수) */
public record CreateItemCommand(
        Long questionId,
        Long userId,
        String title,
        String seller,
        Integer price,
        List<String> tags,
        String description,
        String imageUrl,
        String linkUrl,
        ItemAdDisclosure adDisclosure
) {
}
