package com.trendizm.backend.feed.application.port;

/**
 * 피드 클릭. 누를 때마다 Redis에만 모으고(DB는 읽지도 쓰지도 않는다), 회원이 피드 페이지를 떠났다고 볼 때 한 번에 반영한다.
 * 반영: feed_clicks에 횟수를 더하고, 최근에 누른 피드로 user_clusters(회원의 알고리즘 클러스터)를 다시 계산한다.
 * - 5분 동안 클릭이 없으면 떠난 것으로 본다. 스케줄러가 1분마다 확인한다(flushIdleClicks)
 * - 피드 페이지에 새로 들어올 때도 반영한다(flushClicks, FeedService.getFeeds 첫 요청)
 * 보관: feed_clicks는 마지막으로 누른 지 90일이 지나면 지운다(deleteExpiredClicks). user_clusters는 회원이 보고 고치는 설정이라
 * 보관 기간 없이 두고, 다음 반영 때 남은 기록으로 다시 계산한다. 탈퇴 회원을 익명화하면 둘 다 지운다(deleteRecordsOf).
 */
public interface FeedClickService {

    /**
     * 피드를 눌렀다. 같은 피드를 2초 안에 다시 누르면 세지 않는다. 없는 피드나 숨긴 피드도 오류 없이 받고, 반영할 때 뺀다.
     * Redis가 응답하지 않으면 이 클릭은 버린다(예외를 던지지 않는다)
     */
    void recordClick(Long userId, Long feedId);

    /** 그 회원이 모아 둔 클릭을 지금 반영한다. 반영하지 못하면 클릭을 Redis에 되돌리고 예외를 던지지 않는다 */
    void flushClicks(Long userId);

    /** 5분 동안 누르지 않은 회원의 클릭을 반영한다. 반영한 회원 수를 준다 */
    int flushIdleClicks();

    /**
     * 그 회원의 피드 기록을 모두 지운다: 반영 전 클릭(Redis), 클릭 기록(feed_clicks), 회원 클러스터(user_clusters).
     * 탈퇴 회원 익명화(MemberAnonymizedEvent)와 같은 트랜잭션에서 부른다
     */
    void deleteRecordsOf(Long userId);

    /** 보관 기간(마지막으로 누른 지 90일)이 지난 클릭 기록(feed_clicks)을 지우고 지운 수를 준다 */
    int deleteExpiredClicks();
}
