package com.trendizm.backend.rating.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.rating.application.dto.RatingContentAdminSummaryResponse;
import com.trendizm.backend.rating.application.dto.RatingParticipantsResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 관리자 호불호 평점 관리의 콘텐츠 조회. 관리자 API(admin 패키지)가 부른다.
 * 숨김·숨김 해제는 RatingService.changeContentVisibility
 */
public interface RatingAdminService {

    /**
     * 콘텐츠 목록(최신 등록순, 숨긴 콘텐츠 포함). visibility는 all, public, hidden. 그 밖이면 RATING_INVALID_VISIBILITY_FILTER.
     * category는 대분류 slug(예: media)이고 비우면 전체, 없는 slug면 RATING_INVALID_CATEGORY.
     * keyword는 제목에서 대소문자 없이 찾고, 비우면 거르지 않는다
     */
    PageResponse<RatingContentAdminSummaryResponse> getContents(String visibility, String category, String keyword, int page,
                                                                int size);

    /** 참여자(공개 후기) 많은 공개 콘텐츠 limit개. 같으면 최신 등록순이고, 참여자가 없는 콘텐츠는 넣지 않는다 */
    List<RatingContentAdminSummaryResponse> getTopContents(int limit);

    /**
     * 후기 id → 콘텐츠 id. reviewIds 중 contentIds에 속한 후기만 준다(숨긴 후기 포함). 없는 후기는 빠진다.
     * 관리자 목록에서 대기 신고가 걸린 후기를 콘텐츠별로 묶을 때 쓴다. 후기 id가 많아도 나눠서 조회한다
     */
    Map<Long, Long> getReviewContentIds(Collection<Long> reviewIds, Collection<Long> contentIds);

    /** 콘텐츠에 공개 후기를 남긴 회원. 숨긴 콘텐츠도 된다. 콘텐츠가 없으면 RATING_CONTENT_NOT_FOUND */
    RatingParticipantsResponse getParticipants(Long contentId);
}
