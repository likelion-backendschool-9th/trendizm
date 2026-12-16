package com.trendizm.backend.feed.application.port;

import com.trendizm.backend.feed.application.dto.FeedsClustersMeResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersPreviewResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersResponse;
import com.trendizm.backend.global.response.PageResponse;
import java.util.Collection;
import java.util.List;

/**
 * 회원의 알고리즘 클러스터 검색·조회·설정. 로그인 회원만 부른다(SecurityConfig).
 * 피드 화면의 키워드 목록(getPreviewClusters)만 로그인 없이도 부른다.
 * user_clusters는 회원이 누른 피드로 계산한다(FeedClickService). 회원이 여기서 직접 바꿀 수도 있지만, 그 뒤 클릭을 반영하면
 * 최근에 누른 피드로 처음부터 다시 계산해 덮어쓴다. 그래서 직접 넣은 클러스터는 빠지고 지운 클러스터는 돌아올 수 있다.
 */
public interface UserClusterService {

    /** 검색 한 페이지의 클러스터 수 */
    int PAGE_SIZE = 50;

    /** 키워드 목록(getPreviewClusters)의 클러스터 수 */
    int PREVIEW_SIZE = 30;

    /**
     * 피드 화면의 키워드 목록. 최대 PREVIEW_SIZE개다. viewerId는 비로그인이면 null이다.
     * - 로그인 회원: 그 회원의 클러스터 중 열린 클러스터(공개이거나 회원 취향과 이름이 같은 것, getMyClusters와 같은 순서)를
     *   먼저 넣는다(mine true). 칩을 누르면 열린 클러스터의 공개 피드로만 걸러서, 클릭으로 들어온 비공개 클러스터와
     *   이은 공개 피드가 없는 클러스터는 뺀다(눌러도 영상이 없다)
     * - 남는 자리: 인기 클러스터로 채운다(로그인 회원이면 mine false, 비로그인이면 null). 인기 클러스터는 공개 클러스터 중
     *   이은 공개 피드가 많은 것부터(같으면 최근에 만든 것부터)이고, 이은 공개 피드가 없는 클러스터와 이미 넣은 내 클러스터는 빠진다
     */
    List<FeedsClustersPreviewResponse> getPreviewClusters(Long viewerId);

    /** 공개 클러스터 중 이름에 query가 들어간 것(대소문자 무시). 최근에 만든 것부터 PAGE_SIZE개씩, page는 0부터 */
    PageResponse<FeedsClustersResponse> searchClusters(String query, int page);

    /** 그 회원의 클러스터. 연관도 높은 순, 같으면 클러스터 id 순 */
    List<FeedsClustersMeResponse> getMyClusters(Long userId);

    /**
     * 그 회원의 클러스터를 clusterIds로 바꾸고, 바꾼 뒤의 목록을 getMyClusters와 같은 순서로 돌려준다.
     * 같은 id가 여러 번 있어도 한 번으로 본다. 비어 있으면 모두 지운다. 최대 UserCluster.MAX_PER_USER개다.
     * - 이미 있던 클러스터는 연관도를 그대로 둔다(비공개 클러스터여도 남길 수 있다. 클릭으로 계산되어 들어온 것이다)
     * - 새로 넣는 클러스터는 공개 클러스터여야 하고, 연관도는 가장 높은 값(100)이다.
     *   없거나 공개 클러스터가 아니면 FEED_CLUSTER_NOT_FOUND(400)를 던지고 아무것도 바꾸지 않는다
     * - 목록에 없는 클러스터는 지운다
     */
    List<FeedsClustersMeResponse> replaceMyClusters(Long userId, Collection<Long> clusterIds);
}
