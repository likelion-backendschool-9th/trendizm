package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.feed.application.dto.FeedAdminClusterResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedAdminService;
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
import java.time.LocalDateTime;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자용 피드 조회와 숨김(admin 패키지가 부르는 in 포트).
 * 데이터: A(공개, 썸네일 있음) → B(숨김) → C(공개) 순으로 저장한다
 */
@SpringBootTest
@Transactional
class FeedAdminServiceTest {

    @Autowired private FeedAdminService feedAdminService;
    @Autowired private FeedRepository feedRepository;
    @Autowired private FeedClusterRepository feedClusterRepository;
    @Autowired private ClusterRepository clusterRepository;
    @Autowired private EntityManager entityManager;

    private Long a;
    private Long b;
    private Long c;

    @BeforeEach
    void setUp() {
        a = feedRepository.save(Feed.create(FeedPlatform.instagram, "A1", FeedFormat.LONG, "A", "게시자", "a.jpg",
                "https://www.instagram.com/reel/A1/", 30, 100L, LocalDateTime.of(2026, 12, 1, 9, 0))).getId();
        Feed hidden = Feed.create(FeedPlatform.youtube, "B1", FeedFormat.SHORT, "B", null, null,
                "https://www.youtube.com/shorts/B1", null, null, null);
        hidden.hide();
        b = feedRepository.save(hidden).getId();
        c = feedRepository.save(Feed.create(FeedPlatform.youtube, "C1", FeedFormat.SHORT, "C", null, null,
                "https://www.youtube.com/shorts/C1", null, null, null)).getId();
    }

    @Test
    @DisplayName("목록은 최근에 저장한 피드부터 숨긴 피드도 준다. hidden이면 숨긴 피드만, public이면 공개 피드만이다. 다른 도메인이 받도록 enum 대신 글자로 준다")
    void 목록() {
        PageResponse<AdminFeedsResponse> all = feedAdminService.getFeeds("all", null, null, null, null, 0, 2);

        assertThat(all.content()).extracting(AdminFeedsResponse::id).containsExactly(c, b);
        assertThat(all.totalElements()).isEqualTo(3);
        assertThat(all.hasNext()).isTrue();
        assertThat(feedAdminService.getFeeds("all", null, null, null, null, 1, 2).content()).extracting(AdminFeedsResponse::id).containsExactly(a);
        assertThat(feedAdminService.getFeeds("hidden", null, null, null, null, 0, 20).content()).extracting(AdminFeedsResponse::id).containsExactly(b);
        assertThat(feedAdminService.getFeeds("public", null, null, null, null, 0, 20).content()).extracting(AdminFeedsResponse::id)
                .containsExactly(c, a);

        AdminFeedsResponse first = feedAdminService.getFeeds("public", null, null, null, null, 0, 20).content().getLast();
        assertThat(first.platform()).isEqualTo("instagram");
        assertThat(first.format()).isEqualTo("long");
        assertThat(first.durationSeconds()).isEqualTo(30);
        assertThat(first.clusters()).isEmpty();
        assertThat(first.thumbnailUrl()).isEqualTo("/images/feeds/a.jpg");
        assertThat(first.hidden()).isFalse();
    }

    @Test
    @DisplayName("숨기고 풀면 상태가 바뀌고(변경 감지로 저장) 바꾼 피드를 준다. 이미 그 상태여도 오류 없이 그대로다")
    void 숨기기_풀기() {
        assertThat(feedAdminService.changeVisibility(a, true).hidden()).isTrue();
        assertThat(feedAdminService.changeVisibility(a, true).hidden()).isTrue();
        assertThat(status(a)).isEqualTo(FeedStatus.HIDDEN);

        assertThat(feedAdminService.changeVisibility(b, false).hidden()).isFalse();
        assertThat(status(b)).isEqualTo(FeedStatus.PUBLIC);
    }

    @Test
    @DisplayName("없는 피드를 숨기거나 풀면 FEED_NOT_FOUND")
    void 없는_피드() {
        assertThatThrownBy(() -> feedAdminService.changeVisibility(9_999_999L, true))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(FeedErrorCode.FEED_NOT_FOUND));
    }

    @Test
    @DisplayName("상태·형식·플랫폼·검색으로 거르고 숨긴 피드도 전체 목록에 남긴다. 검색은 대소문자를 무시하고 %·_를 글자 그대로 찾는다")
    void 필터() {
        feedRepository.save(Feed.create(FeedPlatform.x, "P1", FeedFormat.LONG, "100%_real", "Percent", null,
                "https://x.com/Percent/status/P1", 12, 1L, null));

        assertThat(words("all", null, null, null)).contains("A", "B", "C", "100%_real");
        assertThat(words("hidden", null, null, null)).containsExactly("B");
        assertThat(words("public", "long", "instagram", null)).containsExactly("A");
        assertThat(words("public", "short", "youtube", null)).containsExactly("C");
        assertThat(words("all", null, null, "percent")).containsExactly("100%_real");
        assertThat(words("all", null, null, "%_")).containsExactly("100%_real");
        assertThat(words("all", null, "x", "없는말")).isEmpty();
    }

    @Test
    @DisplayName("형식·플랫폼·상태가 허용 값이 아니면 feed가 400 오류를 던진다")
    void 잘못된_필터() {
        assertError(() -> feedAdminService.getFeeds("PUBLIC", null, null, null, null, 0, 20), FeedErrorCode.FEED_INVALID_STATUS);
        assertError(() -> feedAdminService.getFeeds("opened", null, null, null, null, 0, 20), FeedErrorCode.FEED_INVALID_STATUS);
        assertError(() -> feedAdminService.getFeeds("all", "LONG", null, null, null, 0, 20), FeedErrorCode.FEED_INVALID_FORMAT);
        assertError(() -> feedAdminService.getFeeds("all", "clip", null, null, null, 0, 20), FeedErrorCode.FEED_INVALID_FORMAT);
        assertError(() -> feedAdminService.getFeeds("all", null, "YOUTUBE", null, null, 0, 20), FeedErrorCode.FEED_INVALID_PLATFORM);
        assertError(() -> feedAdminService.getFeeds("all", null, "threads", null, null, 0, 20), FeedErrorCode.FEED_INVALID_PLATFORM);
        assertError(() -> feedAdminService.getFeeds("all", null, null, null, "PUBLISHED", 0, 20), FeedErrorCode.FEED_INVALID_SORT);
        assertError(() -> feedAdminService.getFeeds("all", null, null, null, "latest", 0, 20), FeedErrorCode.FEED_INVALID_SORT);
    }

    @Test
    @DisplayName("collected는 저장 역순이 기본이다. published는 게시일 최신순이고 없으면 맨 뒤, 같으면 id 역순이다. 필터와 함께 쓰이고 페이지가 이어진다")
    void 정렬() {
        Long january = save("tiktok", "JAN", "1월", LocalDateTime.of(2026, 1, 1, 0, 0));
        Long juneLow = save("instagram", "JUN1", "6월앞", LocalDateTime.of(2026, 6, 6, 12, 0));
        Long juneHigh = save("youtube", "JUN2", "6월뒤", LocalDateTime.of(2026, 6, 6, 12, 0));

        // 저장 순: a, b, c, january, juneLow, juneHigh. a만 2026-12-01이고 b·c는 게시일이 없다
        assertThat(ids(null)).containsExactly(juneHigh, juneLow, january, c, b, a);
        assertThat(ids("collected")).containsExactly(juneHigh, juneLow, january, c, b, a);
        assertThat(ids("")).containsExactly(juneHigh, juneLow, january, c, b, a);
        assertThat(ids("published")).containsExactly(a, juneHigh, juneLow, january, c, b);

        assertThat(feedAdminService.getFeeds("all", null, "youtube", null, "published", 0, 20).content())
                .extracting(AdminFeedsResponse::id).containsExactly(juneHigh, c, b);
        assertThat(feedAdminService.getFeeds("all", null, "youtube", null, "collected", 0, 20).content())
                .extracting(AdminFeedsResponse::id).containsExactly(juneHigh, c, b);

        assertThat(pageIds("published", 0)).containsExactly(a, juneHigh);
        assertThat(pageIds("published", 1)).containsExactly(juneLow, january);
        assertThat(pageIds("published", 2)).containsExactly(c, b);
    }

    private Long save(String platform, String externalId, String title, LocalDateTime publishedAt) {
        return feedRepository.save(Feed.create(FeedPlatform.fromSlug(platform).orElseThrow(), externalId, FeedFormat.SHORT,
                title, "게시", null, "https://example.com/" + externalId, 8, 1L, publishedAt)).getId();
    }

    private List<Long> ids(String sort) {
        return feedAdminService.getFeeds("all", null, null, null, sort, 0, 20).content().stream()
                .map(AdminFeedsResponse::id).toList();
    }

    private List<Long> pageIds(String sort, int page) {
        return feedAdminService.getFeeds("all", null, null, null, sort, page, 2).content().stream()
                .map(AdminFeedsResponse::id).toList();
    }

    @Test
    @DisplayName("클러스터는 연관도가 높은 순으로 최대 5개다. 클러스터 행이 없는 연결은 빼고 남은 것 중 5개다. 한 페이지의 클러스터는 피드 수만큼 조회가 늘지 않는다")
    void 클러스터() {
        // 클러스터가 있는 피드 세 개. 피드마다 따로 읽으면 연결·이름 조회가 피드 수만큼 늘어난다
        Long first = saveTiktok("T1");
        link(first, "낮은", false, 10);
        link(first, "다섯", true, 50);
        link(first, "넷", false, 60);
        link(first, "셋", true, 70);
        link(first, "둘", false, 80);
        link(first, "하나", true, 90);
        // DB에서 클러스터 행만 지운 연결(FK가 없다). 연관도가 가장 높아도 빠지고 여섯째가 들어온다
        feedClusterRepository.save(FeedCluster.create(first, 9_999_999L, 99));
        Long second = saveTiktok("T2");
        link(second, "둘째 피드", true, 40);
        Long third = saveTiktok("T3");
        link(third, "셋째 피드", false, 30);

        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        boolean wasEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        List<AdminFeedsResponse> content;
        long statements;
        try {
            content = feedAdminService.getFeeds("all", "short", "tiktok", null, null, 0, 20).content();
            statements = statistics.getPrepareStatementCount();
        } finally {
            // 같은 스프링 컨텍스트를 쓰는 다른 테스트에 켜진 채로 남지 않게 되돌린다
            statistics.setStatisticsEnabled(wasEnabled);
        }

        assertThat(content).extracting(AdminFeedsResponse::id).containsExactly(third, second, first);
        assertThat(content.get(2).clusters())
                .extracting(FeedAdminClusterResponse::name, FeedAdminClusterResponse::relevance, FeedAdminClusterResponse::isPublic)
                .containsExactly(
                        tuple("하나", 90, true),
                        tuple("둘", 80, false),
                        tuple("셋", 70, true),
                        tuple("넷", 60, false),
                        tuple("다섯", 50, true));
        assertThat(content.get(1).clusters()).extracting(FeedAdminClusterResponse::name).containsExactly("둘째 피드");
        assertThat(content.get(0).clusters()).extracting(FeedAdminClusterResponse::name).containsExactly("셋째 피드");
        // 목록 조회·개수·연결·클러스터 이름. 피드 수(3)와 상관없이 이보다 많아지지 않는다
        assertThat(statements).isLessThanOrEqualTo(5);
    }

    private Long saveTiktok(String externalId) {
        return feedRepository.save(Feed.create(FeedPlatform.tiktok, externalId, FeedFormat.SHORT, "클러스터 " + externalId,
                "게시", null, "https://www.tiktok.com/@게시/video/" + externalId, 8, 3L, null)).getId();
    }

    @Test
    @DisplayName("현황은 전체·공개·숨김 수다. 숨기고 풀면 공개와 숨김만 바뀌고 전체는 그대로다")
    void 현황() {
        assertThat(feedAdminService.getStats()).isEqualTo(new AdminFeedsStatsResponse(3, 2, 1));

        feedAdminService.changeVisibility(a, true);
        assertThat(feedAdminService.getStats()).isEqualTo(new AdminFeedsStatsResponse(3, 1, 2));

        feedAdminService.changeVisibility(a, false);
        assertThat(feedAdminService.getStats()).isEqualTo(new AdminFeedsStatsResponse(3, 2, 1));
    }

    private List<String> words(String status, String format, String platform, String query) {
        return feedAdminService.getFeeds(status, format, platform, query, null, 0, 20).content().stream()
                .map(AdminFeedsResponse::title).toList();
    }

    private void link(Long feedId, String name, boolean open, int relevance) {
        Cluster cluster = Cluster.create(name);
        if (open) {
            cluster.open();
        }
        Long clusterId = clusterRepository.save(cluster).getId();
        feedClusterRepository.save(FeedCluster.create(feedId, clusterId, relevance));
    }

    private static void assertError(Runnable call, FeedErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    /** DB에 저장된 값을 보려고 영속성 컨텍스트를 비우고 읽는다 */
    private FeedStatus status(Long feedId) {
        entityManager.flush();
        entityManager.clear();
        return feedRepository.findById(feedId).orElseThrow().getStatus();
    }
}
