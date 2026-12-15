package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.application.dto.AdminItemsQuestionsResponse;
import com.trendizm.backend.admin.application.dto.AdminItemsStatsResponse;
import com.trendizm.backend.admin.application.port.AdminItemService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 트렌드 아이템 관리. 질문 글 숨김·해제는 PUT /api/admin/moderation/item-questions/{id}/visibility */
@RestController
@RequestMapping("/api/admin/items")
@RequiredArgsConstructor
public class AdminItemController {

    private final AdminItemService itemService;

    /**
     * 질문 글 목록(최신순, 숨긴 글 포함)과 작성자·처리 대기 신고 수. status는 all(기본), public(게시 중), hidden(숨김),
     * accused(처리 대기 신고가 있는 글. 현황의 accused와 같은 글들이다).
     * category는 대분류 slug(fashion 등, 비우면 전체), q는 제목에서 찾을 글자.
     * 예: GET /api/admin/items/questions?status=hidden&amp;category=fashion&amp;q=양말&amp;page=0&amp;size=20
     */
    @GetMapping("/questions")
    public PageResponse<AdminItemsQuestionsResponse> getQuestions(
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(required = false)
            @Size(max = 30, message = "카테고리는 30자 이하여야 합니다.") String category,
            @RequestParam(required = false)
            @Size(max = 100, message = "검색어는 100자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return itemService.getQuestions(status, category, q, page, size);
    }

    /** 질문 글 수(전체, 게시 중, 숨김)와 처리 대기 신고가 있는 질문 글 수 */
    @GetMapping("/stats")
    public AdminItemsStatsResponse getStats() {
        return itemService.getStats();
    }
}
