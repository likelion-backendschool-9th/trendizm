package com.trendizm.backend.feed.application.port;

import com.trendizm.backend.feed.application.dto.FeedAdminSummary;
import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자용 피드 조회와 숨김. 관리자 API(admin 패키지)가 부른다. 다른 도메인에서 부를 수 있게 enum 대신 boolean을 주고받는다.
 * 숨긴 피드(HIDDEN)는 사용자 목록(FeedService)에 나오지 않고 클릭도 세지 않는다(FeedClickService). 행과 썸네일은 지우지 않는다.
 */
public interface FeedAdminService {

    /**
     * 피드 목록을 최근에 저장한 것부터(id 내림차순). 사용자 목록과 달리 숨긴 피드도 준다.
     * hidden이 true면 숨긴 피드만, false면 공개 피드만, null이면 모두. page는 0부터, size는 1 이상
     */
    PageResponse<FeedAdminSummary> getFeeds(Boolean hidden, int page, int size);

    /**
     * 피드를 숨기거나(hidden = true) 숨김을 푼다(false). 이미 그 상태면 그대로 두고 오류 없이 준다. 바꾼 피드를 돌려준다.
     * 없는 피드면 FEED_NOT_FOUND
     */
    FeedAdminSummary changeVisibility(Long feedId, boolean hidden);
}
