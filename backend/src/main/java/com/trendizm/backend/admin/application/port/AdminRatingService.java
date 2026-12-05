package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminRatingContentSummary;
import com.trendizm.backend.admin.application.dto.AdminRatingTraits;
import com.trendizm.backend.global.response.PageResponse;
import java.util.List;

/** 관리자 호불호 평점 관리 */
public interface AdminRatingService {

    /** 참여도 순위에 보여 줄 콘텐츠 수 */
    int RANKING_LIMIT = 10;

    /** 콘텐츠 목록과 처리 대기 신고 수. 필터와 실패는 RatingAdminService.getContents와 같다 */
    PageResponse<AdminRatingContentSummary> getContents(String visibility, String category, String keyword, int page,
                                                        int size);

    /** 참여자 많은 공개 콘텐츠 상위 RANKING_LIMIT개 */
    List<AdminRatingContentSummary> getRanking();

    /** 콘텐츠에 좋아요·싫어요한 회원 특성. 콘텐츠가 없으면 RATING_CONTENT_NOT_FOUND */
    AdminRatingTraits getTraits(Long contentId);

    /** 콘텐츠 숨기기(hidden = true)·숨김 해제(false). 콘텐츠가 없으면 RATING_CONTENT_NOT_FOUND */
    void changeContentVisibility(Long contentId, boolean hidden);
}
