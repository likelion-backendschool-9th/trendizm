package com.trendizm.backend.feed.application.port;

import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersResponse;
import com.trendizm.backend.global.response.PageResponse;
import java.util.Collection;
import java.util.List;

/**
 * 클러스터 관리(관리자). 공개 클러스터(clusters.public = true)의 피드가 공개 피드 목록에 나온다(FeedService).
 * 공개 클러스터가 하나도 없으면 피드 목록은 FEED_NOT_OPEN(503)이다. 관리자가 목록에서 골라 직접 공개한다.
 * 공개·비공개는 받은 id 중 없는 클러스터가 있으면 FEED_CLUSTER_NOT_FOUND(400)를 던지고 아무것도 바꾸지 않는다.
 * 같은 id가 여러 번 있어도 한 번으로 본다. 이미 그 상태인 클러스터도 오류 없이 결과에 넣는다.
 */
public interface ClusterService {

    /** 한 페이지의 클러스터 수 */
    int PAGE_SIZE = 50;

    /**
     * 클러스터 목록. 최근에 만든 것부터 PAGE_SIZE개씩, page는 0부터.
     * isPublic이 null이면 공개·비공개 모두, query가 null이거나 비어 있으면 이름으로 거르지 않는다(이름 일부, 대소문자 무시)
     */
    PageResponse<AdminFeedsClustersResponse> getClusters(Boolean isPublic, String query, int page);

    /** 공개로 바꾸고, 바꾼 클러스터를 id 순으로 돌려준다 */
    List<AdminFeedsClustersOpenResponse> openClusters(Collection<Long> clusterIds);

    /** 비공개로 바꾸고, 바꾼 클러스터를 id 순으로 돌려준다 */
    List<AdminFeedsClustersCloseResponse> closeClusters(Collection<Long> clusterIds);

    /**
     * 목록과 같은 조건(isPublic, 이름 일부)에 맞는 클러스터 중 지금 비공개인 것만 공개로 바꾼다.
     * 이미 공개인 것은 개수에 넣지 않는다. 맞는 것이 없으면 0이다.
     * 피드 수집 중이면 FEED_COLLECT_RUNNING(수집이 비공개로 만드는 새 클러스터까지 바뀌지 않게).
     * expectedTotal은 화면에서 본 목록의 전체 개수다. 같은 조건으로 센 수와 다르면 FEED_CLUSTER_LIST_CHANGED(보지 않은 클러스터까지 바뀌지 않게).
     */
    AdminFeedsClustersOpenAllResponse openAll(Boolean isPublic, String query, long expectedTotal);

    /** 목록과 같은 조건에 맞는 클러스터 중 지금 공개인 것만 비공개로 바꾼다. 이미 비공개인 것은 개수에 넣지 않는다. 수집 중이면 FEED_COLLECT_RUNNING */
    AdminFeedsClustersCloseAllResponse closeAll(Boolean isPublic, String query, long expectedTotal);
}
