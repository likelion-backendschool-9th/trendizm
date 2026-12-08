package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.feed.application.dto.ClusterResponse;
import com.trendizm.backend.feed.application.dto.UserClusterSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 클러스터 검색(GET /api/feeds/clusters), 조회(GET /api/feeds/clusters/me), 설정(PUT /api/feeds/clusters/me).
 * 데이터: 클러스터 축구·캠핑·캠핑카(공개), 방어·게임(비공개). 회원 USER의 클러스터는 축구(80), 방어(60, 클릭으로 들어온 비공개),
 * 다른 회원 OTHER는 축구(50)
 */
@SpringBootTest
@Transactional
class UserClusterServiceTest {

    private static final long USER = 1L;
    private static final long OTHER = 2L;

    @Autowired private UserClusterService userClusterService;
    @Autowired private ClusterRepository clusterRepository;
    @Autowired private UserClusterRepository userClusterRepository;

    private Long soccer;
    private Long camping;
    private Long camper;
    private Long yellowtail;
    private Long game;

    @BeforeEach
    void setUp() {
        soccer = cluster("축구", true);
        camping = cluster("캠핑", true);
        camper = cluster("캠핑카", true);
        yellowtail = cluster("방어", false);
        game = cluster("게임", false);

        userClusterRepository.save(UserCluster.create(USER, soccer, 80));
        userClusterRepository.save(UserCluster.create(USER, yellowtail, 60));
        userClusterRepository.save(UserCluster.create(OTHER, soccer, 50));
    }

    @Test
    @DisplayName("검색은 공개 클러스터만, 이름 일부(대소문자 무시, 앞뒤 공백 무시)로 찾고 최근에 만든 것부터 50개씩 준다")
    void 검색() {
        Long nba = cluster("NBA 하이라이트", true);

        PageResponse<ClusterResponse> result = userClusterService.searchClusters(" 캠핑 ", 0);
        assertThat(result.content()).extracting(ClusterResponse::id, ClusterResponse::name)
                .containsExactly(tuple(camper, "캠핑카"), tuple(camping, "캠핑"));
        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(UserClusterService.PAGE_SIZE);

        assertThat(userClusterService.searchClusters("nba", 0).content()).extracting(ClusterResponse::id)
                .containsExactly(nba);
        // 비공개 클러스터는 이름이 맞아도 나오지 않는다
        assertThat(userClusterService.searchClusters("방어", 0).content()).isEmpty();
        assertThat(userClusterService.searchClusters("캠핑", 1).content()).isEmpty();
    }

    @Test
    @DisplayName("내 클러스터는 연관도 높은 순, 같으면 클러스터 id 순이다. 다른 회원의 클러스터와 없는 클러스터를 가리키는 줄은 나오지 않는다")
    void 내_클러스터() {
        userClusterRepository.save(UserCluster.create(USER, camper, 60));
        userClusterRepository.save(UserCluster.create(USER, 9_999_999L, 90));

        // 캠핑카와 방어는 연관도가 같아서 클러스터 id 순(먼저 만든 캠핑카가 앞)이다
        assertThat(userClusterService.getMyClusters(USER))
                .extracting(UserClusterSummary::id, UserClusterSummary::name, UserClusterSummary::relevance)
                .containsExactly(tuple(soccer, "축구", 80), tuple(camper, "캠핑카", 60), tuple(yellowtail, "방어", 60));
        assertThat(userClusterService.getMyClusters(3L)).isEmpty();
    }

    @Test
    @DisplayName("설정은 보낸 목록으로 바꾼다. 있던 클러스터는 연관도를 그대로 두고(비공개여도 남는다), 새 클러스터는 100으로 넣고, 빠진 클러스터는 지운다")
    void 설정() {
        List<UserClusterSummary> result = userClusterService.replaceMyClusters(USER,
                List.of(camping, yellowtail, camping));

        assertThat(result).extracting(UserClusterSummary::id, UserClusterSummary::relevance)
                .containsExactly(tuple(camping, 100), tuple(yellowtail, 60));
        assertThat(userClusterService.getMyClusters(USER)).isEqualTo(result);
        // 다른 회원의 클러스터는 그대로다
        assertThat(userClusterService.getMyClusters(OTHER)).extracting(UserClusterSummary::id, UserClusterSummary::relevance)
                .containsExactly(tuple(soccer, 50));
    }

    @Test
    @DisplayName("같은 목록을 다시 보내면 아무것도 바뀌지 않고, 빈 목록을 보내면 모두 지운다")
    void 같은_목록과_빈_목록() {
        assertThat(userClusterService.replaceMyClusters(USER, List.of(yellowtail, soccer)))
                .extracting(UserClusterSummary::id, UserClusterSummary::relevance)
                .containsExactly(tuple(soccer, 80), tuple(yellowtail, 60));

        assertThat(userClusterService.replaceMyClusters(USER, List.of())).isEmpty();
        assertThat(userClusterRepository.countByUserId(USER)).isZero();
        assertThat(userClusterRepository.countByUserId(OTHER)).isEqualTo(1);
    }

    @Test
    @DisplayName("새로 넣는 클러스터가 없거나 비공개면 FEED_CLUSTER_NOT_FOUND이고 아무것도 바꾸지 않는다")
    void 쓸_수_없는_클러스터() {
        assertNotFound(List.of(camping, game));
        assertNotFound(List.of(camping, 9_999_999L));

        assertThat(userClusterService.getMyClusters(USER))
                .extracting(UserClusterSummary::id, UserClusterSummary::relevance)
                .containsExactly(tuple(soccer, 80), tuple(yellowtail, 60));
    }

    private void assertNotFound(List<Long> clusterIds) {
        assertThatThrownBy(() -> userClusterService.replaceMyClusters(USER, clusterIds))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(FeedErrorCode.FEED_CLUSTER_NOT_FOUND));
    }

    private Long cluster(String name, boolean open) {
        Cluster cluster = Cluster.create(name);
        if (open) {
            cluster.open();
        }
        return clusterRepository.save(cluster).getId();
    }
}
