package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.feed.application.dto.FeedAdminCluster;
import com.trendizm.backend.feed.application.dto.FeedAdminStats;
import com.trendizm.backend.feed.application.dto.FeedAdminSummary;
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
    @DisplayName("목록은 최근에 저장한 피드부터 숨긴 피드도 준다. hidden이 true면 숨긴 피드만, false면 공개 피드만이다. 다른 도메인이 받도록 enum 대신 글자로 준다")
    void 목록() {
        PageResponse<FeedAdminSummary> all = feedAdminService.getFeeds(null, 0, 2);

        assertThat(all.content()).extracting(FeedAdminSummary::id).containsExactly(c, b);
        assertThat(all.totalElements()).isEqualTo(3);
        assertThat(all.hasNext()).isTrue();
        assertThat(feedAdminService.getFeeds(null, 1, 2).content()).extracting(FeedAdminSummary::id).containsExactly(a);
        assertThat(feedAdminService.getFeeds(true, 0, 20).content()).extracting(FeedAdminSummary::id).containsExactly(b);
        assertThat(feedAdminService.getFeeds(false, 0, 20).content()).extracting(FeedAdminSummary::id)
                .containsExactly(c, a);

        FeedAdminSummary first = feedAdminService.getFeeds(false, 0, 20).content().getLast();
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
    @DisplayName("상태·형식·플랫폼·검색으로 거르고 숨긴 피드도 전체 목록에 남긴다. 검색은 대소문자를 무시하고 %·_를 글자 그대로 찾으며 앞뒤의 보이지 않는 글자는 뺀다")
    void 필터() {
        feedRepository.save(Feed.create(FeedPlatform.x, "P1", FeedFormat.LONG, "100%_real", "Percent", null,
                "https://x.com/Percent/status/P1", 12, 1L, null));

        assertThat(words("all", null, null, null)).contains("A", "B", "C", "100%_real");
        assertThat(words("hidden", null, null, null)).containsExactly("B");
        assertThat(words("public", "long", "instagram", null)).containsExactly("A");
        assertThat(words("public", "short", "youtube", null)).containsExactly("C");
        assertThat(words("all", null, null, "percent")).containsExactly("100%_real");
        assertThat(words("all", null, null, "%_")).containsExactly("100%_real");
        assertThat(words("all", null, null, "\u00A0게시자\u200B")).containsExactly("A");
        assertThat(words("all", null, "x", "없는말")).isEmpty();
    }

    @Test
    @DisplayName("형식·플랫폼·상태가 허용 값이 아니면 feed가 400 오류를 던진다")
    void 잘못된_필터() {
        assertError(() -> feedAdminService.getFeeds("PUBLIC", null, null, null, 0, 20), FeedErrorCode.FEED_INVALID_STATUS);
        assertError(() -> feedAdminService.getFeeds("opened", null, null, null, 0, 20), FeedErrorCode.FEED_INVALID_STATUS);
        assertError(() -> feedAdminService.getFeeds("all", "LONG", null, null, 0, 20), FeedErrorCode.FEED_INVALID_FORMAT);
        assertError(() -> feedAdminService.getFeeds("all", "clip", null, null, 0, 20), FeedErrorCode.FEED_INVALID_FORMAT);
        assertError(() -> feedAdminService.getFeeds("all", null, "YOUTUBE", null, 0, 20), FeedErrorCode.FEED_INVALID_PLATFORM);
        assertError(() -> feedAdminService.getFeeds("all", null, "threads", null, 0, 20), FeedErrorCode.FEED_INVALID_PLATFORM);
    }

    @Test
    @DisplayName("클러스터는 연관도가 높은 순으로 최대 5개다. 한 페이지의 클러스터는 피드 수만큼 조회가 늘지 않는다")
    void 클러스터() {
        Long feedId = feedRepository.save(Feed.create(FeedPlatform.tiktok, "T1", FeedFormat.SHORT, "클러스터", "게시", null,
                "https://www.tiktok.com/@게시/video/T1", 8, 3L, null)).getId();
        link(feedId, "낮은", false, 10);
        link(feedId, "다섯", true, 50);
        link(feedId, "넷", false, 60);
        link(feedId, "셋", true, 70);
        link(feedId, "둘", false, 80);
        link(feedId, "하나", true, 90);

        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        FeedAdminSummary summary = feedAdminService.getFeeds("all", "short", "tiktok", null, 0, 20).content().getFirst();

        assertThat(summary.clusters()).extracting(FeedAdminCluster::name, FeedAdminCluster::relevance, FeedAdminCluster::isPublic)
                .containsExactly(
                        tuple("하나", 90, true),
                        tuple("둘", 80, false),
                        tuple("셋", 70, true),
                        tuple("넷", 60, false),
                        tuple("다섯", 50, true));
        // 목록 조회·개수·연결·클러스터 이름. 피드마다 다시 읽으면 이보다 많다
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(5);
    }

    @Test
    @DisplayName("현황은 전체·공개·숨김 수다. 숨기고 풀면 공개와 숨김만 바뀌고 전체는 그대로다")
    void 현황() {
        assertThat(feedAdminService.getStats()).isEqualTo(new FeedAdminStats(3, 2, 1));

        feedAdminService.changeVisibility(a, true);
        assertThat(feedAdminService.getStats()).isEqualTo(new FeedAdminStats(3, 1, 2));

        feedAdminService.changeVisibility(a, false);
        assertThat(feedAdminService.getStats()).isEqualTo(new FeedAdminStats(3, 2, 1));
    }

    private List<String> words(String status, String format, String platform, String query) {
        return feedAdminService.getFeeds(status, format, platform, query, 0, 20).content().stream()
                .map(FeedAdminSummary::title).toList();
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
