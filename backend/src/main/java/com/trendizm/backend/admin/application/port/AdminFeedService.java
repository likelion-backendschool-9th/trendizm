package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.feed.application.dto.AdminFeedVisibilityResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자 피드 리스트. 조회·현황·숨김은 feed의 FeedAdminService로만 넘긴다.
 * 수집·클러스터 공개·썸네일 정리는 기존 피드 관리 API(FeedAdminController)를 그대로 쓴다
 */
public interface AdminFeedService {

    /**
     * 피드 목록(숨긴 피드 포함). status·format·platform·query·sort는 FeedAdminService.getFeeds와 같다.
     * sort를 비우면 최근 저장순(collected)이다. query의 앞뒤 보이지 않는 글자는 넘기기 전에 지운다
     */
    PageResponse<AdminFeedsResponse> getFeeds(String status, String format, String platform, String query, String sort,
                                              int page, int size);

    /** 전체·공개·숨김 피드 수 */
    AdminFeedsStatsResponse getStats();

    /**
     * 피드를 숨기거나(hidden = true) 숨김을 푼다. 바꾼 피드를 돌려준다.
     * 없는 피드면 feed가 FEED_NOT_FOUND(404)를 던진다
     */
    AdminFeedVisibilityResponse changeVisibility(Long feedId, boolean hidden);
}
