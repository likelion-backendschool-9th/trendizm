package com.trendizm.backend.feed.application.port;

import com.trendizm.backend.feed.application.dto.AdminFeedVisibilityResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자용 피드 조회와 숨김. 관리자 API(admin 패키지)가 부른다. 다른 도메인에서 부를 수 있게 enum 대신 글자를 주고받는다.
 * 숨긴 피드(HIDDEN)는 사용자 목록(FeedService)에 나오지 않고 클릭도 세지 않는다(FeedClickService). 행과 썸네일은 지우지 않는다.
 */
public interface FeedAdminService {

    /**
     * 관리자 목록. 숨긴 피드도 준다.
     * status는 all(전체), public(공개), hidden(숨김). format은 long·short, platform은 youtube·instagram·tiktok·x.
     * 비우면 그 조건은 거르지 않는다. 없는 값이면 FEED_INVALID_STATUS·FEED_INVALID_FORMAT·FEED_INVALID_PLATFORM.
     * sort는 collected(기본, 최근 저장순·id 내림차순) 또는 published(게시일 최신순, 없으면 맨 뒤, 같으면 id 내림차순).
     * 비우면 collected. 없는 값이면 FEED_INVALID_SORT.
     * query는 제목·게시자 이름 일부(대소문자 무시, %·_는 글자 그대로). 앞뒤의 보이지 않는 글자는 부르는 쪽(admin)이 지워서 넘긴다. null·빈 문자열이면 모두.
     * page는 0부터, size는 1 이상
     */
    PageResponse<AdminFeedsResponse> getFeeds(String status, String format, String platform, String query, String sort,
                                              int page, int size);

    /** 전체·공개·숨김 피드 수 */
    AdminFeedsStatsResponse getStats();

    /**
     * 피드를 숨기거나(hidden = true) 숨김을 푼다(false). 이미 그 상태면 그대로 두고 오류 없이 준다. 바꾼 피드를 돌려준다.
     * 없는 피드면 FEED_NOT_FOUND
     */
    AdminFeedVisibilityResponse changeVisibility(Long feedId, boolean hidden);
}
