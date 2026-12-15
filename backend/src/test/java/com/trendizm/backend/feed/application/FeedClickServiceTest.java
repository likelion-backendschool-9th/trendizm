package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.trendizm.backend.auth.support.MutableClock;
import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.in.FeedClickServiceImpl;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClickRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.application.port.out.external.CachedFeedClick;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedClick;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.feed.support.InMemoryFeedClickCache;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 피드 클릭 모으기와 반영. 시각을 정하려고 서비스를 직접 만든다(테스트 Clock, 이 테스트만 쓰는 메모리 클릭 모음).
 * 스프링 빈을 쓰지 않아 반영 트랜잭션이 테스트 트랜잭션에 참여하고, 테스트가 끝나면 롤백된다.
 * 익명화는 리스너가 부르는 스프링 빈으로 확인한다(익명화 트랜잭션에 참여해서 이것도 롤백된다).
 * 데이터(괄호는 피드의 연관도): A 맛집(90)·방어(40) / B 방어(80) / C 우주(50) / HIDDEN 우주(100), 숨김
 */
@SpringBootTest
@Transactional
class FeedClickServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-07T00:00:00Z");
    private static final long USER = 11L;

    @Autowired private FeedClickRepository feedClickRepository;
    @Autowired private FeedRepository feedRepository;
    @Autowired private FeedClusterRepository feedClusterRepository;
    @Autowired private UserClusterRepository userClusterRepository;
    @Autowired private ClusterRepository clusterRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationEventPublisher eventPublisher;
    /** 스프링 빈(익명화 리스너가 부르는 서비스)이 쓰는 클릭 모음 */
    @Autowired private InMemoryFeedClickCache springClickCache;

    private final InMemoryFeedClickCache cache = new InMemoryFeedClickCache();
    private final MutableClock clock = new MutableClock(T0);
    private FeedClickService service;

    private Long food;
    private Long yellowtail;
    private Long space;
    private Long a;
    private Long b;
    private Long c;
    private Long hidden;

    @BeforeEach
    void setUp() {
        service = service(feedRepository);
        food = cluster("맛집");
        yellowtail = cluster("방어");
        space = cluster("우주");
        a = feed("A", food, 90, yellowtail, 40);
        b = feed("B", yellowtail, 80);
        c = feed("C", space, 50);
        hidden = feed("HIDDEN", space, 100);
        entityManager.createQuery("update Feed x set x.status = :status where x.id = :id")
                .setParameter("status", FeedStatus.HIDDEN).setParameter("id", hidden).executeUpdate();
    }

    @Test
    @DisplayName("같은 피드를 2초 안에 다시 누르면 세지 않는다. 반영하면 피드마다 횟수와 마지막 시각을 남기고, 회원 클러스터를 계산한다")
    void 클릭_반영() {
        service.recordClick(USER, a);
        at(Duration.ofSeconds(1));
        service.recordClick(USER, a);
        at(Duration.ofMillis(2500));
        service.recordClick(USER, a);
        at(Duration.ofSeconds(3));
        service.recordClick(USER, b);

        service.flushClicks(USER);

        assertThat(clicks(USER)).extracting(FeedClick::getFeedId, FeedClick::getClickCount, FeedClick::getLastClickedAt)
                .containsExactly(tuple(b, 1, local(T0.plusSeconds(3))), tuple(a, 2, local(T0.plusMillis(2500))));
        // 클러스터 점수(피드 연관도 × 누른 횟수의 합): 맛집 90×2 = 180, 방어 40×2 + 80 = 160 → 가장 높은 점수를 100으로
        assertThat(userClusters(USER)).containsExactlyInAnyOrder(tuple(food, 100), tuple(yellowtail, 89));
        assertThat(cache.peek(USER)).isEmpty();
    }

    @Test
    @DisplayName("다시 반영하면 횟수를 더한다. 회원 클러스터는 바뀐 연관도만 고치고(id 그대로), 빠진 클러스터는 지우고, 새 클러스터는 넣는다")
    void 다시_반영() {
        Long kept = userClusterRepository.save(UserCluster.create(USER, yellowtail, 5)).getId();
        userClusterRepository.save(UserCluster.create(USER, space, 70));

        service.recordClick(USER, b);
        service.flushClicks(USER);

        // 방어 80 → 100. 우주는 누른 피드에 없어서 지운다
        assertThat(userClusters(USER)).containsExactly(tuple(yellowtail, 100));

        at(Duration.ofMinutes(1));
        service.recordClick(USER, b);
        service.recordClick(USER, a);
        service.flushClicks(USER);

        assertThat(clicks(USER)).extracting(FeedClick::getFeedId, FeedClick::getClickCount, FeedClick::getLastClickedAt)
                .containsExactlyInAnyOrder(tuple(b, 2, local(T0.plusSeconds(60))), tuple(a, 1, local(T0.plusSeconds(60))));
        // 방어 80×2 + 40 = 200, 맛집 90 → 45
        assertThat(userClusters(USER)).containsExactlyInAnyOrder(tuple(yellowtail, 100), tuple(food, 45));
        assertThat(userClusterRepository.findByUserId(USER))
                .filteredOn(link -> link.getClusterId().equals(yellowtail))
                .extracting(UserCluster::getId).containsExactly(kept);
    }

    @Test
    @DisplayName("회원 클러스터는 최근에 누른 피드 200개로만 계산한다")
    void 최근_200개() {
        Long old = cluster("예전");
        Long oldFeed = feed("OLD", old, 100);
        feedClickRepository.save(FeedClick.create(USER, oldFeed, 50, local(T0.minusSeconds(1000)), T0));
        for (int i = 0; i < 200; i++) {
            Long recent = feed("R" + i, space, 10);
            feedClickRepository.save(FeedClick.create(USER, recent, 1, local(T0.minusSeconds(999 - i)), T0));
        }

        service.recordClick(USER, b);
        service.flushClicks(USER);

        // 가장 오래된 두 피드(OLD, R0)는 빠진다. 우주 10×199 = 1990, 방어 80 → 4
        assertThat(userClusters(USER)).containsExactlyInAnyOrder(tuple(space, 100), tuple(yellowtail, 4));
    }

    @Test
    @DisplayName("없는 피드와 숨긴 피드의 클릭은 반영할 때 버린다")
    void 셀_수_없는_피드() {
        service.recordClick(USER, hidden);
        service.recordClick(USER, 9_999_999L);

        service.flushClicks(USER);

        assertThat(clicks(USER)).isEmpty();
        assertThat(userClusters(USER)).isEmpty();
        assertThat(cache.peek(USER)).isEmpty();
    }

    @Test
    @DisplayName("1분 확인은 5분 동안 누르지 않은 회원만 반영한다. 아직 누르고 있는 회원은 다음 확인 때 반영한다")
    void 떠난_회원만_반영() {
        long other = 12L;
        service.recordClick(USER, a);
        at(Duration.ofMinutes(4));
        service.recordClick(other, c);

        at(Duration.ofMinutes(5));
        assertThat(service.flushIdleClicks()).isEqualTo(1);
        assertThat(clicks(USER)).hasSize(1);
        assertThat(clicks(other)).isEmpty();
        assertThat(cache.peek(other)).hasSize(1);

        at(Duration.ofMinutes(9));
        assertThat(service.flushIdleClicks()).isEqualTo(1);
        assertThat(userClusters(other)).containsExactly(tuple(space, 100));
        assertThat(service.flushIdleClicks()).isZero();
    }

    @Test
    @DisplayName("DB에 반영하지 못하면 클릭을 버리지 않고 되돌려, 다음 확인 때 다시 반영한다")
    void 반영_실패() {
        FeedRepository broken = mock(FeedRepository.class);
        given(broken.findByIdInAndStatus(anyCollection(), any()))
                .willThrow(new DataAccessResourceFailureException("DB 연결 실패"));
        FeedClickService failing = service(broken);
        failing.recordClick(USER, a);
        at(Duration.ofSeconds(1));
        failing.recordClick(USER, b);

        failing.flushClicks(USER);
        at(Duration.ofMinutes(10));
        assertThat(failing.flushIdleClicks()).isZero();

        assertThat(cache.peek(USER)).extracting(CachedFeedClick::feedId, CachedFeedClick::count)
                .containsExactlyInAnyOrder(tuple(a, 1), tuple(b, 1));
        assertThat(service.flushIdleClicks()).isEqualTo(1);
        assertThat(clicks(USER)).hasSize(2);
    }

    @Test
    @DisplayName("보관 기간(마지막으로 누른 지 90일)이 지난 클릭 기록만 지운다. 회원 클러스터는 그대로 둔다")
    void 보관_기간() {
        long other = 12L;
        feedClickRepository.save(FeedClick.create(USER, a, 1, local(T0.minus(Duration.ofDays(91))), T0));
        feedClickRepository.save(FeedClick.create(USER, b, 3, local(T0.minus(Duration.ofDays(89))), T0));
        feedClickRepository.save(FeedClick.create(other, c, 1, local(T0.minus(Duration.ofDays(90)).minusSeconds(1)), T0));
        userClusterRepository.save(UserCluster.create(USER, food, 100));

        assertThat(service.deleteExpiredClicks()).isEqualTo(2);

        assertThat(clicks(USER)).extracting(FeedClick::getFeedId).containsExactly(b);
        assertThat(clicks(other)).isEmpty();
        assertThat(userClusters(USER)).containsExactly(tuple(food, 100));
    }

    @Test
    @DisplayName("탈퇴 회원 익명화 이벤트를 받으면 그 회원의 반영 전 클릭(Redis), 클릭 기록, 회원 클러스터를 지운다. 다른 회원 것은 남는다")
    void 익명화() {
        long anonymized = 911L;
        long other = 912L;
        feedClickRepository.save(FeedClick.create(anonymized, a, 1, local(T0), T0));
        feedClickRepository.save(FeedClick.create(other, a, 1, local(T0), T0));
        userClusterRepository.save(UserCluster.create(anonymized, food, 100));
        userClusterRepository.save(UserCluster.create(other, food, 100));
        springClickCache.record(anonymized, b, T0, Duration.ofSeconds(2), 200);

        // 익명화와 같은 트랜잭션에서 바로 처리된다(커밋을 기다리지 않는다)
        eventPublisher.publishEvent(new MemberAnonymizedEvent(anonymized));

        assertThat(clicks(anonymized)).isEmpty();
        assertThat(userClusters(anonymized)).isEmpty();
        assertThat(springClickCache.peek(anonymized)).isEmpty();
        assertThat(clicks(other)).hasSize(1);
        assertThat(userClusters(other)).hasSize(1);
    }

    private FeedClickService service(FeedRepository feeds) {
        return new FeedClickServiceImpl(cache, feedClickRepository, feeds, feedClusterRepository,
                userClusterRepository, transactionTemplate, clock);
    }

    /** 시각을 T0 + elapsed로 둔다 */
    private void at(Duration elapsed) {
        clock.set(T0.plus(elapsed));
    }

    private Long cluster(String name) {
        return clusterRepository.save(Cluster.create(name)).getId();
    }

    /** links: 클러스터 id, 연관도를 번갈아 */
    private Long feed(String title, long... links) {
        Feed feed = feedRepository.save(Feed.create(FeedPlatform.youtube, "id-" + title, FeedFormat.SHORT, title,
                null, null, "https://www.youtube.com/shorts/" + title, null, null, null));
        for (int i = 0; i < links.length; i += 2) {
            feedClusterRepository.save(FeedCluster.create(feed.getId(), links[i], (int) links[i + 1]));
        }
        return feed.getId();
    }

    /** DB에 저장된 값을 보려고 영속성 컨텍스트를 비우고 읽는다. 최근에 누른 순 */
    private List<FeedClick> clicks(long userId) {
        entityManager.flush();
        entityManager.clear();
        return feedClickRepository.findByUserIdOrderByLastClickedAtDesc(userId, PageRequest.of(0, 500));
    }

    private List<Tuple> userClusters(long userId) {
        entityManager.flush();
        entityManager.clear();
        return userClusterRepository.findByUserId(userId).stream()
                .map(link -> tuple(link.getClusterId(), link.getRelevance()))
                .toList();
    }

    private static LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }
}
