package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.lookup.application.dto.MemeAdminStats;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummary;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 밈 등록 관리의 조회. /api/admin/**은 ADMIN만 쓸 수 있다.
 * 숨기기·숨김 해제는 PUT /api/admin/moderation/memes/{id}/visibility (AdminModerationController)
 */
@RestController
@RequestMapping("/api/admin/memes")
@RequiredArgsConstructor
public class AdminMemeController {

    private final AdminMemeService memeService;

    /**
     * 문서 목록(최신순, 숨긴 문서 포함). status는 all(기본), visible(공개 중, 경고 문서 포함), hidden(숨김).
     * q는 단어나 원문 URL에서 찾을 글자. 예: GET /api/admin/memes?status=hidden&amp;q=억까&amp;page=0&amp;size=20
     */
    @GetMapping
    public PageResponse<MemeAdminSummary> getMemes(
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(required = false)
            @Size(max = 500, message = "검색어는 500자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return memeService.getMemes(status, q, page, size);
    }

    /** 문서 수: 전체, 공개 중(경고 문서 포함), 숨김 */
    @GetMapping("/stats")
    public MemeAdminStats getStats() {
        return memeService.getStats();
    }
}
