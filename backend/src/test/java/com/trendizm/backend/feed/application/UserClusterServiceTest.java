package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;

import com.trendizm.backend.feed.application.dto.FeedsClustersPreviewResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersMeResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.feed.application.port.in.lib.PreferenceQuestions;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 클러스터 검색(GET /api/feeds/clusters), 조회(GET /api/feeds/clusters/me), 설정(PUT /api/feeds/clusters/me),
 * 키워드 목록(GET /api/feeds/clusters/preview).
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
    @Autowired private FeedRepository feedRepository;
    @Autowired private FeedClusterRepository feedClusterRepository;

    /** 회원 취향(다른 도메인). 기본은 고른 값 없음이다 */
    @MockitoBean private MemberService memberService;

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

        PageResponse<FeedsClustersResponse> result = userClusterService.searchClusters(" 캠핑 ", 0);
        assertThat(result.content()).extracting(FeedsClustersResponse::id, FeedsClustersResponse::name)
                .containsExactly(tuple(camper, "캠핑카"), tuple(camping, "캠핑"));
        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(UserClusterService.PAGE_SIZE);

        assertThat(userClusterService.searchClusters("nba", 0).content()).extracting(FeedsClustersResponse::id)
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
                .extracting(FeedsClustersMeResponse::id, FeedsClustersMeResponse::name, FeedsClustersMeResponse::relevance)
                .containsExactly(tuple(soccer, "축구", 80), tuple(camper, "캠핑카", 60), tuple(yellowtail, "방어", 60));
        assertThat(userClusterService.getMyClusters(3L)).isEmpty();
    }

    @Test
    @DisplayName("설정은 보낸 목록으로 바꾼다. 있던 클러스터는 연관도를 그대로 두고(비공개여도 남는다), 새 클러스터는 100으로 넣고, 빠진 클러스터는 지운다")
    void 설정() {
        List<FeedsClustersMeResponse> result = userClusterService.replaceMyClusters(USER,
                List.of(camping, yellowtail, camping));

        assertThat(result).extracting(FeedsClustersMeResponse::id, FeedsClustersMeResponse::relevance)
                .containsExactly(tuple(camping, 100), tuple(yellowtail, 60));
        assertThat(userClusterService.getMyClusters(USER)).isEqualTo(result);
        // 다른 회원의 클러스터는 그대로다
        assertThat(userClusterService.getMyClusters(OTHER)).extracting(FeedsClustersMeResponse::id, FeedsClustersMeResponse::relevance)
                .containsExactly(tuple(soccer, 50));
    }

    @Test
    @DisplayName("같은 목록을 다시 보내면 아무것도 바뀌지 않고, 빈 목록을 보내면 모두 지운다")
    void 같은_목록과_빈_목록() {
        assertThat(userClusterService.replaceMyClusters(USER, List.of(yellowtail, soccer)))
                .extracting(FeedsClustersMeResponse::id, FeedsClustersMeResponse::relevance)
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
                .extracting(FeedsClustersMeResponse::id, FeedsClustersMeResponse::relevance)
                .containsExactly(tuple(soccer, 80), tuple(yellowtail, 60));
    }

    @Test
    @DisplayName("키워드 목록: 비로그인이면 공개 클러스터를 이은 공개 피드가 많은 것부터(같으면 최근에 만든 것부터) 주고 mine은 null이다. 비공개 클러스터와 공개 피드가 없는 클러스터는 빠지고 숨긴 피드는 세지 않는다")
    void 키워드_목록_비로그인() {
        Long nba = cluster("NBA 하이라이트", true);
        // 캠핑 공개 피드 2개, 축구 공개 1개 + 숨김 1개, NBA 공개 1개(축구보다 나중에 만듦), 캠핑카 숨김만, 방어(비공개) 공개 3개
        feed("a", false, camping, yellowtail);
        feed("b", false, camping, soccer, yellowtail);
        feed("c", true, soccer, camper);
        feed("d", false, nba, yellowtail);

        assertThat(userClusterService.getPreviewClusters(null))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::name,
                        FeedsClustersPreviewResponse::isPublic, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(camping, "캠핑", true, null), tuple(nba, "NBA 하이라이트", true, null),
                        tuple(soccer, "축구", true, null));
    }

    @Test
    @DisplayName("키워드 목록: 로그인 회원은 내 클러스터 중 열린 클러스터를 연관도 순으로 먼저 주고(mine true) 남는 자리를 인기 클러스터로 채운다(mine false). 클러스터가 없는 회원은 인기 클러스터만이다")
    void 키워드_목록_회원() {
        feed("a", false, camping);
        feed("s", false, soccer);
        feed("y", false, yellowtail);
        userClusterRepository.save(UserCluster.create(USER, 9_999_999L, 90));

        // 방어는 비공개라 빠진다(눌러도 영상이 없다). 축구는 인기 클러스터이기도 하지만 내 클러스터로 한 번만 나온다
        assertThat(userClusterService.getPreviewClusters(USER))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::isPublic, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(soccer, true, true), tuple(camping, true, false));
        // 취향에 방어가 있으면 열린 클러스터라 나온다
        given(memberService.findProfileValues(USER, PreferenceQuestions.CODES)).willReturn(List.of("방어"));
        assertThat(userClusterService.getPreviewClusters(USER))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::isPublic, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(soccer, true, true), tuple(yellowtail, false, true), tuple(camping, true, false));
        // 클러스터가 없는 회원은 인기 클러스터만이다(공개 피드 수가 같아 최근에 만든 캠핑이 앞)
        assertThat(userClusterService.getPreviewClusters(3L))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(camping, false), tuple(soccer, false));
        // 열린 클러스터가 없는 회원(비공개 클러스터만 있음)도 인기 클러스터만이다
        userClusterRepository.save(UserCluster.create(5L, game, 90));
        assertThat(userClusterService.getPreviewClusters(5L))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(camping, false), tuple(soccer, false));

        // 내 클러스터만으로 다 차면 인기 클러스터는 들어가지 않는다
        for (int i = 0; i < UserClusterService.PREVIEW_SIZE + 5; i++) {
            Long id = cluster("키워드 " + i, true);
            feed("k" + i, false, id);
            userClusterRepository.save(UserCluster.create(4L, id, 100 - i));
        }
        List<FeedsClustersPreviewResponse> many = userClusterService.getPreviewClusters(4L);
        assertThat(many).hasSize(UserClusterService.PREVIEW_SIZE);
        assertThat(many).allMatch(cluster -> Boolean.TRUE.equals(cluster.mine()));
        assertThat(many.getFirst().name()).isEqualTo("키워드 0");
        assertThat(many.getLast().name()).isEqualTo("키워드 " + (UserClusterService.PREVIEW_SIZE - 1));
    }

    @Test
    @DisplayName("키워드 목록: 내 클러스터가 3개면 인기 클러스터로 남은 자리를 채워 30개를 주고, 내 클러스터와 겹치는 인기 클러스터는 내 클러스터로 한 번만 나온다")
    void 키워드_목록_인기로_채우기() {
        // 인기 클러스터 PREVIEW_SIZE개. 공개 피드가 하나씩이라 최근에 만든 것이 앞이다
        List<Long> popular = new ArrayList<>();
        for (int i = 0; i < UserClusterService.PREVIEW_SIZE; i++) {
            Long id = cluster("인기 " + i, true);
            feed("p" + i, false, id);
            popular.add(id);
        }
        // 내 클러스터 3개 중 하나(인기 0)는 인기 클러스터와 겹친다. 축구·캠핑카는 인기 0보다 먼저 만들어서 인기 순서로는 뒤다
        feed("s", false, soccer);
        feed("c", false, camper);
        long member = 6L;
        userClusterRepository.save(UserCluster.create(member, soccer, 90));
        userClusterRepository.save(UserCluster.create(member, popular.getFirst(), 80));
        userClusterRepository.save(UserCluster.create(member, camper, 70));

        List<FeedsClustersPreviewResponse> result = userClusterService.getPreviewClusters(member);

        assertThat(result).hasSize(UserClusterService.PREVIEW_SIZE);
        assertThat(result.subList(0, 3))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(soccer, true), tuple(popular.getFirst(), true), tuple(camper, true));
        // 인기 순서(인기 29 → 인기 1)에서 겹치는 인기 0을 빼고 남은 27자리를 채운다
        List<FeedsClustersPreviewResponse> filled = result.subList(3, UserClusterService.PREVIEW_SIZE);
        assertThat(filled).extracting(FeedsClustersPreviewResponse::id)
                .containsExactlyElementsOf(popular.reversed().subList(0, UserClusterService.PREVIEW_SIZE - 3));
        assertThat(filled).allMatch(cluster -> Boolean.FALSE.equals(cluster.mine()));
    }

    @Test
    @DisplayName("키워드 목록: 내 클러스터라도 이은 공개 피드가 없으면(숨긴 피드만 있어도) 공개·비공개 모두 빠진다")
    void 키워드_목록_피드_없는_내_클러스터() {
        feed("s", false, soccer);
        feed("h", true, camper);
        long member = 7L;
        // 방어는 취향과 이름이 같아 열린 클러스터지만 피드가 없다
        given(memberService.findProfileValues(member, PreferenceQuestions.CODES)).willReturn(List.of("방어"));
        userClusterRepository.save(UserCluster.create(member, yellowtail, 95));
        userClusterRepository.save(UserCluster.create(member, camping, 90));
        userClusterRepository.save(UserCluster.create(member, camper, 80));
        userClusterRepository.save(UserCluster.create(member, soccer, 70));

        // 인기 클러스터도 축구 하나뿐이라(내 클러스터와 겹침) 채울 것이 없다
        assertThat(userClusterService.getPreviewClusters(member))
                .extracting(FeedsClustersPreviewResponse::id, FeedsClustersPreviewResponse::mine)
                .containsExactly(tuple(soccer, true));
    }

    private void feed(String externalId, boolean hidden, Long... clusterIds) {
        Feed feed = Feed.create(FeedPlatform.youtube, externalId, FeedFormat.SHORT, externalId, "채널", null,
                "https://www.youtube.com/shorts/" + externalId, 30, 100L, LocalDateTime.of(2026, 12, 1, 12, 0));
        if (hidden) {
            feed.hide();
        }
        Long feedId = feedRepository.save(feed).getId();
        for (Long clusterId : clusterIds) {
            feedClusterRepository.save(FeedCluster.create(feedId, clusterId, 50));
        }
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
