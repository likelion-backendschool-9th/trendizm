package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** 관리자 클러스터 목록(GET /api/admin/feeds/clusters)과 공개·비공개(POST /api/admin/feeds/clusters/open·close) */
@SpringBootTest
@Transactional
class ClusterServiceTest {

    @Autowired private ClusterService clusterService;
    @Autowired private ClusterRepository clusterRepository;
    @Autowired private FeedRepository feedRepository;
    @Autowired private FeedClusterRepository feedClusterRepository;
    @Autowired private EntityManager entityManager;

    private Long food;
    private Long space;
    private Long fish;

    @BeforeEach
    void setUp() {
        food = clusterRepository.save(Cluster.create("맛집")).getId();
        space = clusterRepository.save(Cluster.create("우주")).getId();
        fish = clusterRepository.save(Cluster.create("방어")).getId();
    }

    @Test
    @DisplayName("목록은 id가 큰 것부터이고, 공개 여부와 이름 일부(대소문자 무시)로 거른다. 클러스터마다 숨기지 않은 피드 수가 붙는다")
    void 목록() {
        Long nasa = clusterRepository.save(Cluster.create("NASA 100%")).getId();
        clusterService.openClusters(List.of(space));
        feed("F1", food);
        feed("F2", food);
        feed("F3", space);
        Long hidden = feed("F4", food);
        entityManager.createQuery("update Feed x set x.status = :status where x.id = :id")
                .setParameter("status", FeedStatus.HIDDEN).setParameter("id", hidden).executeUpdate();

        PageResponse<AdminFeedsClustersResponse> all = clusterService.getClusters(null, null, 0);
        assertThat(all.content()).extracting(AdminFeedsClustersResponse::id, AdminFeedsClustersResponse::name, AdminFeedsClustersResponse::isPublic,
                        AdminFeedsClustersResponse::feedCount)
                .containsExactly(tuple(nasa, "NASA 100%", false, 0L), tuple(fish, "방어", false, 0L),
                        tuple(space, "우주", true, 1L), tuple(food, "맛집", false, 2L));
        assertThat(all.totalElements()).isEqualTo(4);
        assertThat(all.size()).isEqualTo(50);

        assertThat(clusterService.getClusters(true, null, 0).content()).extracting(AdminFeedsClustersResponse::id)
                .containsExactly(space);
        assertThat(clusterService.getClusters(false, " 맛 ", 0).content()).extracting(AdminFeedsClustersResponse::id)
                .containsExactly(food);
        assertThat(clusterService.getClusters(null, "nasa", 0).content()).extracting(AdminFeedsClustersResponse::id)
                .containsExactly(nasa);
        // %·_는 글자 그대로 찾는다
        assertThat(clusterService.getClusters(null, "0%", 0).content()).extracting(AdminFeedsClustersResponse::id)
                .containsExactly(nasa);
        assertThat(clusterService.getClusters(null, "_", 0).content()).isEmpty();
        assertThat(clusterService.getClusters(true, "맛", 0).content()).isEmpty();
        assertThat(clusterService.getClusters(null, null, 1).content()).isEmpty();
    }

    @Test
    @DisplayName("받은 클러스터를 공개·비공개로 바꾸고 id 순으로 돌려준다. 같은 id는 한 번으로 보고, 받지 않은 클러스터는 그대로다")
    void 공개와_비공개() {
        List<AdminFeedsClustersOpenResponse> opened = clusterService.openClusters(List.of(space, food, space));

        assertThat(opened).extracting(AdminFeedsClustersOpenResponse::id, AdminFeedsClustersOpenResponse::name,
                        AdminFeedsClustersOpenResponse::isPublic)
                .containsExactly(tuple(food, "맛집", true), tuple(space, "우주", true));
        assertThat(isPublic(food)).isTrue();
        assertThat(isPublic(space)).isTrue();
        assertThat(isPublic(fish)).isFalse();

        List<AdminFeedsClustersCloseResponse> closed = clusterService.closeClusters(List.of(food, fish));

        assertThat(closed).extracting(AdminFeedsClustersCloseResponse::id, AdminFeedsClustersCloseResponse::isPublic)
                .containsExactly(tuple(food, false), tuple(fish, false));
        assertThat(isPublic(food)).isFalse();
        assertThat(isPublic(space)).isTrue();
    }

    @Test
    @DisplayName("화면에서 본 개수와 지금 개수가 다르면(그사이 클러스터가 늘었으면) FEED_CLUSTER_LIST_CHANGED이고 아무것도 바꾸지 않는다")
    void 본_개수와_다르면_전체_변경_거절() {
        long seen = clusterService.getClusters(false, null, 0).totalElements();
        Long added = clusterRepository.save(Cluster.create("새로 수집된 묶음")).getId();

        assertThatThrownBy(() -> clusterService.openAll(false, null, seen))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(FeedErrorCode.FEED_CLUSTER_LIST_CHANGED);
        assertThat(isPublic(added)).isFalse();
        assertThat(isPublic(food)).isFalse();

        // 다시 본 개수로 누르면 바뀐다. 검색어는 목록처럼 앞뒤 공백을 지우고 센다
        assertThat(clusterService.openAll(false, null, seen + 1).changed()).isEqualTo(seen + 1);
        assertThat(clusterService.closeAll(null, " 맛 ", clusterService.getClusters(null, "맛", 0).totalElements())
                .changed()).isEqualTo(1);
    }

    @Test
    @DisplayName("조건에 맞는 비공개만 공개로, 공개만 비공개로 바꾸고 이미 그 상태인 것은 개수에서 뺀다")
    void 조건에_맞는_전체를_바꾼다() {
        clusterService.openClusters(List.of(space));
        Long nasa = clusterRepository.save(Cluster.create("NASA 100%")).getId();
        Long hundred = clusterRepository.save(Cluster.create("100")).getId();
        Long underscored = clusterRepository.save(Cluster.create("a_b")).getId();

        long privateFood = clusterService.getClusters(false, "  맛 ", 0).totalElements();
        AdminFeedsClustersOpenAllResponse openedFood = openAllSeen(false, "  맛 ");
        assertThat(openedFood.changed()).isEqualTo(privateFood).isEqualTo(1);
        assertThat(isPublic(food)).isTrue();
        assertThat(isPublic(space)).isTrue();
        assertThat(isPublic(fish)).isFalse();
        assertThat(openAllSeen(false, "맛").changed()).isZero();

        AdminFeedsClustersOpenAllResponse openedRest = openAllSeen(null, null);
        assertThat(openedRest.changed()).isEqualTo(4);
        assertThat(isPublic(fish)).isTrue();
        assertThat(isPublic(nasa)).isTrue();
        assertThat(isPublic(hundred)).isTrue();
        assertThat(isPublic(underscored)).isTrue();
        assertThat(openAllSeen(true, null).changed()).isZero();
        assertThat(openAllSeen(null, "없는이름").changed()).isZero();

        AdminFeedsClustersCloseAllResponse closedFood = closeAllSeen(null, "맛");
        assertThat(closedFood.changed()).isEqualTo(1);
        assertThat(isPublic(food)).isFalse();
        assertThat(isPublic(nasa)).isTrue();
        assertThat(closeAllSeen(false, null).changed()).isZero();
        assertThat(closeAllSeen(false, "맛").changed()).isZero();

        assertThat(closeAllSeen(true, "nasa").changed()).isEqualTo(1);
        assertThat(isPublic(nasa)).isFalse();
        assertThat(isPublic(space)).isTrue();
        // %·_는 목록과 같이 글자 그대로다. "0%"는 "NASA 100%"만, "_"는 "a_b"만 고른다
        clusterService.closeClusters(List.of(hundred));
        assertThat(clusterService.getClusters(null, "0%", 0).content()).extracting(AdminFeedsClustersResponse::id)
                .containsExactly(nasa);
        assertThat(openAllSeen(null, "0%").changed()).isEqualTo(1);
        assertThat(isPublic(nasa)).isTrue();
        assertThat(isPublic(hundred)).isFalse();
        assertThat(clusterService.getClusters(null, "_", 0).content()).extracting(AdminFeedsClustersResponse::id)
                .containsExactly(underscored);
        assertThat(closeAllSeen(null, "_").changed()).isEqualTo(1);
        assertThat(isPublic(underscored)).isFalse();
        assertThat(isPublic(space)).isTrue();
    }

    @Test
    @DisplayName("없는 클러스터 id가 하나라도 있으면 FEED_CLUSTER_NOT_FOUND이고 아무것도 바꾸지 않는다")
    void 없는_클러스터() {
        assertThatThrownBy(() -> clusterService.openClusters(List.of(food, 9_999_999L)))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(FeedErrorCode.FEED_CLUSTER_NOT_FOUND));

        assertThat(isPublic(food)).isFalse();
    }

    @Test
    @DisplayName("응답 JSON의 공개 여부 이름은 isPublic이다")
    void 응답_JSON() {
        JsonMapper mapper = JsonMapper.builder().build();

        assertThat(mapper.writeValueAsString(new FeedsClustersResponse(1L, "맛집", true)))
                .isEqualTo("{\"id\":1,\"name\":\"맛집\",\"isPublic\":true}");
        assertThat(mapper.writeValueAsString(new AdminFeedsClustersResponse(1L, "맛집", true, 3)))
                .isEqualTo("{\"id\":1,\"name\":\"맛집\",\"isPublic\":true,\"feedCount\":3}");
    }

    private Long feed(String title, Long clusterId) {
        Feed feed = feedRepository.save(Feed.create(FeedPlatform.youtube, "id-" + title, FeedFormat.SHORT, title,
                null, null, "https://www.youtube.com/shorts/" + title, null, null, null));
        feedClusterRepository.save(FeedCluster.create(feed.getId(), clusterId, 50));
        return feed.getId();
    }

    /** 변경 감지로 DB에 저장됐는지 보려고 영속성 컨텍스트를 비우고 다시 읽는다 */
    /** 화면처럼 같은 조건의 목록 전체 개수를 보고 전체 공개한다 */
    private AdminFeedsClustersOpenAllResponse openAllSeen(Boolean isPublic, String query) {
        return clusterService.openAll(isPublic, query, clusterService.getClusters(isPublic, query, 0).totalElements());
    }

    /** 화면처럼 같은 조건의 목록 전체 개수를 보고 전체 비공개한다 */
    private AdminFeedsClustersCloseAllResponse closeAllSeen(Boolean isPublic, String query) {
        return clusterService.closeAll(isPublic, query, clusterService.getClusters(isPublic, query, 0).totalElements());
    }

    private boolean isPublic(Long clusterId) {
        entityManager.flush();
        entityManager.clear();
        return entityManager.find(Cluster.class, clusterId).isPublic();
    }
}
