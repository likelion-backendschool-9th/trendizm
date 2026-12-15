package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.adapter.in.web.dto.ChangeFeedVisibilityRequest;
import com.trendizm.backend.admin.application.port.AdminFeedService;
import com.trendizm.backend.feed.application.dto.AdminFeedVisibilityResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 피드 리스트. /api/admin/**은 ADMIN만 쓸 수 있다.
 * 수집(POST /api/admin/feeds), 진행(GET /status), 클러스터, 썸네일 정리는 feed의 FeedAdminController가 맡는다.
 * 이 컨트롤러는 그 주소와 메서드가 겹치지 않게 목록·현황·숨김만 연다.
 */
@RestController
@RequestMapping("/api/admin/feeds")
@RequiredArgsConstructor
public class AdminFeedController {

    private final AdminFeedService feedService;

    /**
     * 피드 목록(숨긴 피드 포함).
     * status는 all(기본), public, hidden. format은 long·short, platform은 youtube·instagram·tiktok·x. 비우면 전체.
     * sort는 collected(기본, 최근 저장순) 또는 published(게시일 최신순). 그 밖은 400.
     * q는 제목·게시자 이름 일부. 예: GET /api/admin/feeds?status=hidden&format=short&platform=youtube&sort=published&q=밈
     */
    @GetMapping
    public PageResponse<AdminFeedsResponse> getFeeds(
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(required = false) String format,
            @RequestParam(required = false) String platform,
            @RequestParam(defaultValue = "collected") String sort,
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
        return feedService.getFeeds(status, format, platform, q, sort, page, size);
    }

    /** 전체·공개·숨김 피드 수 */
    @GetMapping("/stats")
    public AdminFeedsStatsResponse getStats() {
        return feedService.getStats();
    }

    /**
     * 피드를 숨기거나 숨김을 푼다. 예: PUT /api/admin/feeds/3/visibility { "hidden": true }
     * 없는 피드면 404
     */
    @PutMapping("/{feedId}/visibility")
    public AdminFeedVisibilityResponse changeVisibility(@PathVariable Long feedId,
                                                        @Valid @RequestBody ChangeFeedVisibilityRequest request) {
        return feedService.changeVisibility(feedId, request.hidden());
    }
}
