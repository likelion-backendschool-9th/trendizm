package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.adapter.in.web.dto.ChangeContentVisibilityRequest;
import com.trendizm.backend.admin.application.dto.AdminRatingsContentTraitsResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsContentsResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsRankingResponse;
import com.trendizm.backend.admin.application.port.AdminRatingService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 호불호 평점 관리. 후기 숨김·해제는 PUT /api/admin/moderation/rating-reviews/{id}/visibility */
@RestController
@RequestMapping("/api/admin/ratings")
@RequiredArgsConstructor
public class AdminRatingController {

    private final AdminRatingService ratingService;

    /**
     * 콘텐츠 목록(최신 등록순, 숨긴 콘텐츠 포함)과 처리 대기 신고 수. visibility는 all(기본), public(공개), hidden(숨김).
     * category는 대분류 slug(media 등, 비우면 전체), q는 제목에서 찾을 글자.
     * 예: GET /api/admin/ratings/contents?visibility=hidden&amp;category=media&amp;q=영화&amp;page=0&amp;size=20
     */
    @GetMapping("/contents")
    public PageResponse<AdminRatingsContentsResponse> getContents(
            @RequestParam(defaultValue = "all") String visibility,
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
        return ratingService.getContents(visibility, category, q, page, size);
    }

    /** 참여자(좋아요 + 싫어요) 많은 공개 콘텐츠 상위 10개. 참여자가 없는 콘텐츠는 넣지 않는다 */
    @GetMapping("/ranking")
    public List<AdminRatingsRankingResponse> getRanking() {
        return ratingService.getRanking();
    }

    /** 콘텐츠에 좋아요·싫어요한 회원의 특성(연령대, 성별, MBTI, 직업, 취미마다 가장 많은 값). 숨긴 콘텐츠도 된다 */
    @GetMapping("/contents/{contentId}/traits")
    public AdminRatingsContentTraitsResponse getTraits(@PathVariable Long contentId) {
        return ratingService.getTraits(contentId);
    }

    /** 콘텐츠 숨기기·숨김 해제. 예: PUT /api/admin/ratings/contents/3/visibility { "hidden": true } */
    @PutMapping("/contents/{contentId}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeVisibility(@PathVariable Long contentId,
                                 @Valid @RequestBody ChangeContentVisibilityRequest request) {
        ratingService.changeContentVisibility(contentId, request.hidden());
    }
}
