package com.trendizm.backend.feed.application.port;

import com.trendizm.backend.feed.application.dto.FeedsCategoriesResponse;
import com.trendizm.backend.feed.application.dto.FeedsResponse;
import java.util.Collection;
import java.util.List;

/**
 * 트렌드 피드 조회. 피드를 만드는 일은 피드 수집(FeedCollectService)이, 클릭 반영은 FeedClickService가 한다.
 * 숨긴 피드(HIDDEN)는 누구에게도 보여 주지 않는다. 목록은 두 목록을 섞어 보여 준다.
 * 두 목록 모두 열린 클러스터만 쓴다: 공개 클러스터(clusters.public = true)와 회원 취향(사용자화 정보)에서 고른 값과 이름이 같은 클러스터.
 * - 개인화 목록: 그 회원의 클러스터(user_clusters, 누른 피드로 계산하고 회원이 직접 바꿀 수도 있다) 중 열린 클러스터에 이어진 피드.
 *   맞는 클러스터마다 (회원 연관도 × 피드 연관도)를 더한 점수 높은 순, 같으면 게시일 최신순.
 *   회원 클러스터라도 관리자가 닫았거나 아직 공개하지 않은 클러스터는 쓰지 않는다(누른 피드로 계산하면 비공개 클러스터도 들어온다)
 * - 공개 목록: 열린 클러스터에 이어진 피드. 개인화 목록에 나오는 피드는 뺀다. 게시일 최신순
 * 개인화 목록의 몫은 0.7 × min(열린 회원 클러스터 수, 50) / 50이다. 한 번 분량(size)마다 그 몫만큼 개인화 피드를 고르게 섞고,
 * 한쪽이 모자라면 다른 쪽으로 채운다. 비로그인이거나 열린 회원 클러스터가 없으면 공개 목록만 보여 준다.
 */
public interface FeedService {

    /**
     * 피드 목록(커서 방식). cursor가 null이면 처음부터다. size는 1~100.
     * type이 null이면 롱폼·숏폼을 모두, 아니면 그 형식의 피드만 준다. 두 목록(개인화·공개)에 같이 적용한다.
     * 커서에는 type이 들어 있지 않으므로 다음 페이지도 같은 type으로 부른다.
     * 로그인 회원이 처음부터 부르면(피드 페이지에 새로 들어옴) 모아 둔 클릭을 먼저 반영한다(FeedClickService.flushClicks).
     * - 공개 클러스터가 하나도 없으면 FEED_NOT_OPEN(503). 관리자가 아직 피드를 열지 않은 상태다
     * - 커서 형식이 틀리면 FEED_INVALID_CURSOR(400)
     */
    FeedsResponse getFeeds(Long viewerId, FeedType type, String cursor, int size);

    /**
     * 클러스터로 거른 피드 목록(커서 방식). 피드 화면에서 클러스터 칩을 골랐을 때 쓴다.
     * clusterIds 중 열린 클러스터(공개 클러스터와 회원 취향과 이름이 같은 클러스터)에 하나라도 이어진 피드를 게시일 최신순으로 준다(OR).
     * 개인화 목록과 섞지 않는다. 비공개이거나 없는 클러스터 id는 무시하고, 남는 게 없으면 빈 목록이다.
     * type·cursor·size와 오류는 getFeeds와 같다. 커서는 getFeeds와 형식이 같지만 공개 목록 위치만 쓴다.
     * clusterIds는 비어 있으면 안 된다(비어 있으면 getFeeds를 부른다).
     * getFeeds와 달리 처음부터 불러도 모아 둔 클릭을 반영하지 않는다(거르는 도중에 칩 목록이 바뀌지 않게)
     */
    FeedsResponse getClusterFeeds(Long viewerId, FeedType type, Collection<Long> clusterIds, String cursor, int size);

    /** 피드 플랫폼 목록. 화면이 피드의 platform 값을 이름(label)으로 바꿀 때 쓴다. 순서는 FeedPlatform 상수 순서다 */
    List<FeedsCategoriesResponse> getCategories();
}
