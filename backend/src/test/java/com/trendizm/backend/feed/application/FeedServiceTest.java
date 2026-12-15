package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.feed.application.dto.FeedResponse;
import com.trendizm.backend.feed.application.dto.FeedsCategoriesResponse;
import com.trendizm.backend.feed.application.dto.FeedsResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.FeedAdminService;
import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.FeedService;
import com.trendizm.backend.feed.application.port.FeedType;
import com.trendizm.backend.feed.application.port.in.lib.PreferenceQuestions;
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
import com.trendizm.backend.feed.support.InMemoryFeedClickCache;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 피드 조회. 목록은 개인화 목록(열린 회원 클러스터 점수순)과 공개 목록(공개 + 취향 이름이 같은 클러스터, 게시일 최신순)을 섞는다.
 * 열린 클러스터는 공개 클러스터와 취향 이름이 같은 클러스터다. 회원 클러스터 중 열리지 않은 클러스터는 개인화에 쓰지 않는다.
 * 목록 조회는 트랜잭션을 열지 않고(NOT_SUPPORTED), 처음부터 부르면 클릭 반영이 따로 트랜잭션을 열어 커밋한다.
 * 그래서 @Transactional을 붙이지 않고 데이터를 커밋한 뒤, 테스트가 끝나면 테이블을 비운다.
 * 취향 값(다른 도메인)은 mock이고, 기본은 고른 값 없음이다.
 * 데이터(공개 클러스터 = public, 괄호는 피드의 연관도, 숨김 = HIDDEN):
 * - 클러스터: 맛집(공개), 우주(공개), 방어(비공개), 게임(비공개)
 * - A 12-01 맛집(90)·우주(50)·방어(40) / B 12-02 방어(80) / C 12-03 09:00 맛집(70) / H 12-03 09:00 맛집(30), C보다 id가 크다
 *   / D 12-04 맛집, 숨김 / E 게시일 없음, 우주(60) / F 12-05 클러스터 없음 / G 12-06 게임(100)
 * - 회원 USER의 클러스터: 방어(100, 비공개), 우주(50). 취향이 없으면 열린 회원 클러스터는 우주뿐이라
 *   개인화 점수(회원 연관도 × 피드 연관도의 합)는 E 3000, A 2500이고 B는 개인화 목록에 없다.
 *   취향에 방어가 있으면 방어도 열려서 B 8000, A 6500, E 3000이다
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM feed_clicks", "DELETE FROM user_clusters", "DELETE FROM feed_clusters",
        "DELETE FROM clusters", "DELETE FROM feeds"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class FeedServiceTest {

    private static final long USER = 1L;
    private static final long USER_WITHOUT_CLUSTERS = 2L;
    private static final long CLICKER = 3L;
    private static final LocalDateTime EPOCH = LocalDateTime.of(1970, 1, 1, 0, 0);

    @Autowired private FeedService feedService;
    @Autowired private FeedAdminService feedAdminService;
    @Autowired private ClusterService clusterService;
    @Autowired private FeedClickService feedClickService;
    @Autowired private FeedRepository feedRepository;
    @Autowired private ClusterRepository clusterRepository;
    @Autowired private FeedClusterRepository feedClusterRepository;
    @Autowired private UserClusterRepository userClusterRepository;
    @Autowired private InMemoryFeedClickCache clickCache;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private MemberService memberService;

    private Long food;
    private Long space;
    private Long yellowtail;
    private Long game;
    private Long a;
    private Long b;
    private Long c;
    private Long h;
    private Long d;
    private Long e;
    private Long f;
    private Long g;

    @BeforeEach
    void setUp() {
        food = cluster("맛집", true);
        space = cluster("우주", true);
        yellowtail = cluster("방어", false);
        game = cluster("게임", false);

        a = feed("A", LocalDateTime.of(2026, 12, 1, 9, 0), link(food, 90), link(space, 50), link(yellowtail, 40));
        b = feed("B", LocalDateTime.of(2026, 12, 2, 9, 0), link(yellowtail, 80));
        c = feed("C", LocalDateTime.of(2026, 12, 3, 9, 0), link(food, 70));
        h = feed("H", LocalDateTime.of(2026, 12, 3, 9, 0), link(food, 30));
        d = feed("D", LocalDateTime.of(2026, 12, 4, 9, 0), link(food, 100));
        e = feed("E", null, link(space, 60));
        f = feed("F", LocalDateTime.of(2026, 12, 5, 9, 0));
        g = feed("G", LocalDateTime.of(2026, 12, 6, 9, 0), link(game, 100));
        feedAdminService.changeVisibility(d, true);

        userClusterRepository.save(UserCluster.create(USER, yellowtail, 100));
        userClusterRepository.save(UserCluster.create(USER, space, 50));
    }

    @AfterEach
    void clearClicks() {
        clickCache.clear();
    }

    @Test
    @DisplayName("플랫폼 목록은 FeedPlatform 상수 순서대로 slug(피드의 platform 값)와 화면 이름을 준다")
    void 플랫폼_목록() {
        assertThat(feedService.getCategories()).extracting(FeedsCategoriesResponse::slug, FeedsCategoriesResponse::label)
                .containsExactly(tuple("youtube", "YouTube"), tuple("instagram", "Instagram"), tuple("x", "X"),
                        tuple("tiktok", "TikTok"));
    }

    @Test
    @DisplayName("숨기면 회원 피드 목록에서 빠지고 풀면 다시 나온다. 현황의 공개·숨김 수가 같이 바뀐다")
    void 숨기면_목록에서_빠지고_풀면_돌아온다() {
        AdminFeedsStatsResponse before = feedAdminService.getStats();
        assertThat(ids(feedService.getFeeds(null, null, null, 20))).contains(a);

        feedAdminService.changeVisibility(a, true);

        assertThat(ids(feedService.getFeeds(null, null, null, 20))).doesNotContain(a);
        assertThat(feedAdminService.getStats())
                .isEqualTo(new AdminFeedsStatsResponse(before.total(), before.visible() - 1, before.hidden() + 1));

        feedAdminService.changeVisibility(a, false);

        assertThat(ids(feedService.getFeeds(null, null, null, 20))).contains(a);
        assertThat(feedAdminService.getStats()).isEqualTo(before);
    }

    @Test
    @DisplayName("비로그인이면 공개 클러스터의 피드만, 숨긴 피드는 빼고 게시일 최신순(같으면 id 큰 것, 게시일 없으면 뒤)으로 한 번씩 보여 준다. 항목에는 피드 값을 그대로 담는다")
    void 비로그인_목록() {
        FeedsResponse result = feedService.getFeeds(null, null, null, 20);

        assertThat(ids(result)).containsExactly(h, c, a, e);
        assertThat(result.nextCursor()).isNull();
        verify(memberService, never()).findProfileValues(anyLong(), anyCollection());

        FeedResponse first = result.content().getFirst();
        assertThat(first.title()).isEqualTo("H");
        assertThat(first.platform()).isEqualTo(FeedPlatform.youtube);
        assertThat(first.externalId()).isEqualTo("id-H");
        assertThat(first.format()).isEqualTo(FeedFormat.SHORT);
        assertThat(first.thumbnailUrl()).isEqualTo("/images/feeds/H.jpg"); // 저장한 파일명(H.jpg)으로 주소를 만든다
        assertThat(first.durationSeconds()).isEqualTo(30);
        assertThat(first.viewCount()).isEqualTo(100L);
        assertThat(first.publishedAt()).isEqualTo(LocalDateTime.of(2026, 12, 3, 9, 0));
    }

    @Test
    @DisplayName("다음 페이지는 nextCursor로 부른다. 커서는 글자 그대로의 정렬 값이고, 게시일이 같은 피드 사이에서 끊겨도 빠지거나 겹치지 않는다")
    void 비로그인_커서() {
        FeedsResponse first = feedService.getFeeds(null, null, null, 1);
        assertThat(ids(first)).containsExactly(h);
        assertThat(first.nextCursor()).isEqualTo("p-.o" + micros(LocalDateTime.of(2026, 12, 3, 9, 0)) + "_" + h);

        FeedsResponse second = feedService.getFeeds(null, null, first.nextCursor(), 2);
        assertThat(ids(second)).containsExactly(c, a);

        FeedsResponse third = feedService.getFeeds(null, null, second.nextCursor(), 2);
        assertThat(ids(third)).containsExactly(e);
        assertThat(third.nextCursor()).isNull();
    }

    @Test
    @DisplayName("공개 클러스터가 하나도 없으면 목록은 FEED_NOT_OPEN, 커서 형식이 틀리면 FEED_INVALID_CURSOR")
    void 목록_오류() {
        assertError(() -> feedService.getFeeds(null, null, "abc", 20), FeedErrorCode.FEED_INVALID_CURSOR);
        assertError(() -> feedService.getFeeds(USER, null, "p1_2.o-", 20), FeedErrorCode.FEED_INVALID_CURSOR);

        jdbcTemplate.update("UPDATE clusters SET public = false");

        assertError(() -> feedService.getFeeds(null, null, null, 20), FeedErrorCode.FEED_NOT_OPEN);
        assertError(() -> feedService.getFeeds(USER, null, null, 20), FeedErrorCode.FEED_NOT_OPEN);
    }

    @Test
    @DisplayName("회원 클러스터가 적으면 개인화 몫이 작아 공개 목록이 먼저 나오고, 공개 목록이 끝나면 개인화 목록(점수순)으로 채운다. 공개 목록에서 개인화 목록의 피드는 뺀다")
    void 로그인_목록() {
        given(memberService.findProfileValues(USER, PreferenceQuestions.CODES)).willReturn(List.of("게임"));

        FeedsResponse result = feedService.getFeeds(USER, null, null, 20);

        // 공개 목록: 공개(맛집·우주) + 취향(게임) 중 열린 회원 클러스터(우주)에 이어진 A·E는 뺀다 → G, H, C
        // 개인화 목록: E 3000, A 2500. 열린 회원 클러스터 1개면 몫이 0.7 × 1/50이라 20칸 중 0칸이다
        assertThat(ids(result)).containsExactly(g, h, c, e, a);
        assertThat(result.nextCursor()).isNull();
    }

    @Test
    @DisplayName("회원 클러스터라도 열리지 않은 클러스터(비공개, 취향과 이름이 다름)는 개인화에 쓰지 않는다. 관리자가 닫으면 개인화에서도 빠지고, 그 피드는 다른 열린 클러스터로 공개 목록에 나온다")
    void 열린_회원_클러스터만() {
        // 방어(비공개)에만 이어진 B는 나오지 않는다. 개인화: E 3000, A 2500
        assertThat(ids(feedService.getFeeds(USER, null, null, 20))).containsExactly(h, c, e, a);

        clusterService.closeClusters(List.of(space));

        // 열린 회원 클러스터가 없어 공개 목록(맛집)만이다. 우주에만 이어진 E는 빠지고, A는 맛집으로 나온다
        assertThat(ids(feedService.getFeeds(USER, null, null, 20))).containsExactly(h, c, a);

        given(memberService.findProfileValues(USER, PreferenceQuestions.CODES)).willReturn(List.of("방어"));

        // 취향과 이름이 같은 방어는 비공개여도 열린 클러스터다. 개인화: B 8000, A 4000
        assertThat(ids(feedService.getFeeds(USER, null, null, 20))).containsExactly(h, c, b, a);
    }

    @Test
    @DisplayName("type을 넘기면 그 형식(롱폼·숏폼)의 피드만 보여 준다. 다음 페이지도 같은 type으로 부른다")
    void 비로그인_형식() {
        jdbcTemplate.update("UPDATE feeds SET format = 'LONG' WHERE id IN (?, ?)", a, e);

        assertThat(ids(feedService.getFeeds(null, FeedType.SHORT, null, 20))).containsExactly(h, c);
        assertThat(ids(feedService.getFeeds(null, FeedType.LONG, null, 20))).containsExactly(a, e);
        assertThat(ids(feedService.getFeeds(null, null, null, 20))).containsExactly(h, c, a, e);

        FeedsResponse first = feedService.getFeeds(null, FeedType.LONG, null, 1);
        assertThat(ids(first)).containsExactly(a);
        FeedsResponse second = feedService.getFeeds(null, FeedType.LONG, first.nextCursor(), 1);
        assertThat(ids(second)).containsExactly(e);
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    @DisplayName("클러스터로 거르면 고른 클러스터 중 하나라도 이어진 피드를 게시일 최신순으로 준다. 숨긴 피드와 열리지 않은 클러스터는 뺀다")
    void 클러스터_거르기() {
        // 맛집: H, C, A(D는 숨김) / 우주: A, E. 둘 다 고르면 A는 한 번만
        assertThat(ids(feedService.getClusterFeeds(null, null, List.of(food), null, 20))).containsExactly(h, c, a);
        assertThat(ids(feedService.getClusterFeeds(null, null, List.of(food, space), null, 20)))
                .containsExactly(h, c, a, e);
        // 방어는 비공개라 거르는 데 쓰지 않는다. 없는 id도 무시한다
        assertThat(ids(feedService.getClusterFeeds(null, null, List.of(yellowtail, 9_999_999L), null, 20))).isEmpty();
        assertThat(ids(feedService.getClusterFeeds(null, null, List.of(space, yellowtail), null, 20)))
                .containsExactly(a, e);
    }

    @Test
    @DisplayName("클러스터로 거른 목록도 개인화와 섞지 않고 커서로 이어 받는다. 형식과 회원 취향(열린 클러스터)을 따른다")
    void 클러스터_거르기_커서와_취향() {
        FeedsResponse first = feedService.getClusterFeeds(USER, null, List.of(food, space), null, 2);
        assertThat(ids(first)).containsExactly(h, c);
        FeedsResponse second = feedService.getClusterFeeds(USER, null, List.of(food, space), first.nextCursor(), 2);
        assertThat(ids(second)).containsExactly(a, e);
        assertThat(second.nextCursor()).isNull();

        jdbcTemplate.update("UPDATE feeds SET format = 'LONG' WHERE id IN (?, ?)", a, e);
        assertThat(ids(feedService.getClusterFeeds(null, FeedType.LONG, List.of(food), null, 20))).containsExactly(a);

        // 취향에 방어가 있으면 방어가 열려서 거를 수 있다
        given(memberService.findProfileValues(USER, PreferenceQuestions.CODES)).willReturn(List.of("방어"));
        assertThat(ids(feedService.getClusterFeeds(USER, null, List.of(yellowtail), null, 20))).containsExactly(b, a);

        assertError(() -> feedService.getClusterFeeds(null, null, List.of(food), "abc", 20),
                FeedErrorCode.FEED_INVALID_CURSOR);
    }

    @Test
    @DisplayName("클러스터로 거른 목록은 처음부터 불러도 모아 둔 클릭을 반영하지 않는다(거르는 도중에 칩 목록이 바뀌지 않게)")
    void 클러스터_거르기는_클릭을_반영하지_않음() {
        feedClickService.recordClick(CLICKER, a);

        feedService.getClusterFeeds(CLICKER, null, List.of(food), null, 20);
        assertThat(userClusterRepository.countByUserId(CLICKER)).isZero();

        // 피드 페이지에 새로 들어오면(getFeeds) 그때 반영한다
        feedService.getFeeds(CLICKER, null, null, 20);
        assertThat(userClusterRepository.countByUserId(CLICKER)).isPositive();
    }

    @Test
    @DisplayName("로그인 회원도 type의 형식만 보여 준다. 개인화 목록과 공개 목록 모두 거른다")
    void 로그인_형식() {
        given(memberService.findProfileValues(USER, PreferenceQuestions.CODES)).willReturn(List.of("게임"));
        jdbcTemplate.update("UPDATE feeds SET format = 'LONG' WHERE id IN (?, ?)", a, e);

        // 롱폼: 개인화 E 3000, A 2500. 공개 목록의 롱폼(A·E)은 열린 회원 클러스터(우주)에 이어져 빠진다
        assertThat(ids(feedService.getFeeds(USER, FeedType.LONG, null, 20))).containsExactly(e, a);
        // 숏폼: 공개 G, H, C. 개인화 목록의 숏폼은 없다(B는 비공개 클러스터에만 이어졌다)
        assertThat(ids(feedService.getFeeds(USER, FeedType.SHORT, null, 20))).containsExactly(g, h, c);
    }

    @Test
    @DisplayName("열린 회원 클러스터가 50개 이상이면 개인화 목록이 70%다. 두 목록을 고르게 섞고, 커서에 두 목록의 위치를 모두 담는다")
    void 로그인_섞기() {
        // 취향에 방어를 넣어 방어도 열고, 피드에 이어지지 않은 공개 클러스터로 열린 회원 클러스터를 50개로 채운다(점수에는 영향이 없다)
        given(memberService.findProfileValues(USER, PreferenceQuestions.CODES)).willReturn(List.of("방어"));
        for (int i = 0; i < 48; i++) {
            userClusterRepository.save(UserCluster.create(USER, cluster("빈 클러스터 " + i, true), 1));
        }
        // 없는 클러스터를 가리키는 줄은 세지 않는다
        userClusterRepository.save(UserCluster.create(USER, 9_999_999L, 1));

        // size 2면 개인화 몫은 round(1.4) = 1칸: 공개, 개인화 순
        FeedsResponse first = feedService.getFeeds(USER, null, null, 2);
        assertThat(ids(first)).containsExactly(h, b);
        assertThat(first.nextCursor()).isEqualTo("p8000_" + micros(LocalDateTime.of(2026, 12, 2, 9, 0)) + "_" + b
                + ".o" + micros(LocalDateTime.of(2026, 12, 3, 9, 0)) + "_" + h);

        FeedsResponse second = feedService.getFeeds(USER, null, first.nextCursor(), 2);
        assertThat(ids(second)).containsExactly(c, a);

        // 공개 목록이 끝나서 개인화 목록으로 채운다
        FeedsResponse third = feedService.getFeeds(USER, null, second.nextCursor(), 2);
        assertThat(ids(third)).containsExactly(e);
        assertThat(third.nextCursor()).isNull();
    }

    @Test
    @DisplayName("회원 클러스터가 없으면 공개 목록만이다. 로그인 회원의 공개 목록에는 취향과 이름이 같은 비공개 클러스터의 피드도 나온다")
    void 회원_클러스터_없음() {
        assertThat(ids(feedService.getFeeds(USER_WITHOUT_CLUSTERS, null, null, 20))).containsExactly(h, c, a, e);

        given(memberService.findProfileValues(USER_WITHOUT_CLUSTERS, PreferenceQuestions.CODES))
                .willReturn(List.of("방어", "클러스터에 없는 취향"));

        assertThat(ids(feedService.getFeeds(USER_WITHOUT_CLUSTERS, null, null, 20))).containsExactly(h, c, b, a, e);
        assertThat(userClusterRepository.countByUserId(USER_WITHOUT_CLUSTERS)).isZero();
    }

    @Test
    @DisplayName("목록을 처음부터 부르면 모아 둔 클릭을 먼저 반영해 회원 클러스터를 다시 계산하고, 그 결과로 보여 준다. 다음 페이지에서는 반영하지 않는다")
    void 첫_페이지_클릭_반영() {
        feedClickService.recordClick(CLICKER, a);
        feedClickService.recordClick(CLICKER, b);

        FeedsResponse first = feedService.getFeeds(CLICKER, null, null, 2);

        // 클러스터 점수(피드 연관도 × 누른 횟수의 합): 방어 40 + 80 = 120, 맛집 90, 우주 50 → 가장 높은 점수를 100으로
        assertThat(userClusterRepository.findByUserId(CLICKER))
                .extracting(UserCluster::getClusterId, UserCluster::getRelevance)
                .containsExactlyInAnyOrder(tuple(yellowtail, 100), tuple(food, 75), tuple(space, 42));
        // 개인화 점수(열린 맛집·우주만): A 90×75 + 50×42 = 8850, C 5250, E 2520, H 2250.
        // B는 비공개 클러스터(방어)에만 이어져 나오지 않는다. 공개 목록은 모두 개인화 목록에 있어서 빈다
        assertThat(ids(first)).containsExactly(a, c);

        feedClickService.recordClick(CLICKER, g);
        FeedsResponse second = feedService.getFeeds(CLICKER, null, first.nextCursor(), 10);

        assertThat(ids(second)).containsExactly(e, h);
        assertThat(clickCache.peek(CLICKER)).hasSize(1);
    }

    private Long cluster(String name, boolean open) {
        Cluster cluster = Cluster.create(name);
        if (open) {
            cluster.open();
        }
        return clusterRepository.save(cluster).getId();
    }

    private static long[] link(Long clusterId, int relevance) {
        return new long[] {clusterId, relevance};
    }

    private Long feed(String title, LocalDateTime publishedAt, long[]... links) {
        Feed feed = feedRepository.save(Feed.create(FeedPlatform.youtube, "id-" + title, FeedFormat.SHORT, title,
                "채널", title + ".jpg", "https://www.youtube.com/shorts/" + title, 30, 100L,
                publishedAt));
        for (long[] link : links) {
            feedClusterRepository.save(FeedCluster.create(feed.getId(), link[0], (int) link[1]));
        }
        return feed.getId();
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    private static long micros(LocalDateTime time) {
        return ChronoUnit.MICROS.between(EPOCH, time);
    }

    private static List<Long> ids(FeedsResponse page) {
        return page.content().stream().map(FeedResponse::id).toList();
    }
}
