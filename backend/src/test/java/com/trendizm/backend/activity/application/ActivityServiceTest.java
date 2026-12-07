package com.trendizm.backend.activity.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.activity.application.dto.PopularSearch;
import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.activity.support.InMemoryActivityDedupStore;
import com.trendizm.backend.activity.support.InMemorySearchCounter;
import com.trendizm.backend.auth.support.MutableClock;
import com.trendizm.backend.lookup.application.dto.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.member.application.dto.MemberAnonymizedEvent;
import com.trendizm.backend.member.application.dto.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 인기 검색어와 활동 기록(#194). Redis 대신 메모리 저장소를 쓰고, 시각은 MutableClock으로 정한다 */
@SpringBootTest
@Transactional
class ActivityServiceTest {

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.parse("2026-12-01T03:00:00Z"));
        }
    }

    @Autowired private ActivityService activityService;
    @Autowired private MutableClock clock;
    @Autowired private InMemorySearchCounter searchCounter;
    @Autowired private InMemoryActivityDedupStore dedupStore;
    @Autowired private MemberService memberService;
    @Autowired private MemeInterpretationService interpretationService;
    @Autowired private MemeModerationService moderationService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationEventPublisher eventPublisher;

    /** 비로그인 방문자 IP를 겹치지 않게 만든다 */
    private final AtomicInteger nextIp = new AtomicInteger();

    private Long writer;
    private Long viewer;

    /** 인기 검색어 결과를 5분 동안 다시 쓰므로, 테스트마다 하루씩 넘겨 앞 테스트의 결과·집계와 섞이지 않게 한다 */
    @BeforeEach
    void setUp() {
        clock.advance(Duration.ofDays(3));
        searchCounter.clear();
        dedupStore.clear();
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "작성자", false));
        viewer = memberService.register(new RegisterMemberCommand("viewer@test.com", "encoded", "보는회원", false));
    }

    private Long meme(String word, String source) {
        return interpretationService.createInterpretation(
                new CreateMemeInterpretationCommand(word, writer, "뜻", "내용", "https://youtube.com/watch?v=" + source, word + " 제목"))
                .memeId();
    }

    /** 비로그인 방문자 count명(서로 다른 IP)이 검색 */
    private void searchByVisitors(String keyword, int count) {
        IntStream.range(0, count).forEach(i -> {
            int n = nextIp.incrementAndGet();
            activityService.recordSearch(keyword, null, "198.51." + (n / 250) + "." + (n % 250 + 1));
        });
    }

    private long logs(String action) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_activity_logs WHERE user_id = ? AND action = ?",
                Long.class, viewer, action);
    }

    @Test
    @DisplayName("인기 검색어: 고유 방문자 수 순. 같은 IP·같은 IPv6 /64 대역은 한 명, IP가 아니거나 없으면 세지 않고, "
            + "공개 문서가 없거나(숨김·경고 단어 포함) 방문자가 3명 미만이면 뺀다")
    void 인기_검색어() {
        meme("럭키비키", "a1");
        meme("킹받네", "a2");
        meme("적은말", "a3");
        Long hidden = meme("숨긴말", "a4");
        moderationService.changeMemeVisibility(hidden, true, "hate");
        meme("경고말", "a5");
        moderationService.changeWordStatus("경고말", "warned");

        searchByVisitors("럭키비키", 4);
        // 킹받네: 같은 IP 5번(1명) + 회원 둘 + 같은 /64 대역의 IPv6 두 주소(1명) = 4명. 대역을 따로 세면 5명이 되어 1위가 된다
        IntStream.range(0, 5).forEach(i -> activityService.recordSearch("킹받네", null, "203.0.113.9"));
        activityService.recordSearch("킹받네", viewer, null);
        activityService.recordSearch("킹받네", writer, null);
        activityService.recordSearch("킹받네", null, "2001:db8:1:2::a");
        activityService.recordSearch("킹받네", null, "2001:db8:1:2:ffff::1");
        List.of("not-an-ip", "1.2.3", "localhost", "").forEach(ip -> activityService.recordSearch("킹받네", null, ip));
        IntStream.range(0, 5).forEach(i -> activityService.recordSearch("킹받네", null, null));
        searchByVisitors("적은말", 2);
        searchByVisitors("숨긴말", 5);
        searchByVisitors("경고말", 5);
        searchByVisitors("문서없는말", 5);

        assertThat(activityService.getPopularSearches()).containsExactly(
                new PopularSearch(1, "럭키비키", 0, true),
                new PopularSearch(2, "킹받네", 0, true));
    }

    @Test
    @DisplayName("인기 검색어: 최근 24시간만 세고, 그 전 24시간 순위와 비교해 오르내림을 준다. 결과는 5분 동안 다시 쓴다")
    void 순위_변화와_캐시() {
        meme("럭키비키", "b1");
        meme("킹받네", "b2");
        searchByVisitors("럭키비키", 5);
        searchByVisitors("킹받네", 3);

        clock.advance(Duration.ofHours(24));
        searchByVisitors("킹받네", 6);
        searchByVisitors("럭키비키", 3);
        assertThat(activityService.getPopularSearches()).containsExactly(
                new PopularSearch(1, "킹받네", 1, false),
                new PopularSearch(2, "럭키비키", -1, false));

        // 5분 안에는 새 검색이 있어도 같은 결과
        searchByVisitors("럭키비키", 10);
        clock.advance(Duration.ofMinutes(4));
        assertThat(activityService.getPopularSearches()).extracting(PopularSearch::keyword)
                .containsExactly("킹받네", "럭키비키");
        clock.advance(Duration.ofMinutes(2));
        assertThat(activityService.getPopularSearches()).extracting(PopularSearch::keyword)
                .containsExactly("럭키비키", "킹받네");
    }

    @Test
    @DisplayName("활동 기록: 로그인 회원의 같은 문서 보기는 10분 안에 한 번만 남는다. 검색어는 남기지 않는다")
    void 활동_기록_중복() {
        Long memeId = meme("럭키비키", "c1");

        activityService.recordSearch("럭키비키", viewer, null);
        activityService.recordMemeView(memeId, viewer);
        activityService.recordMemeView(memeId, viewer);
        assertThat(List.of(logs("SEARCH"), logs("VIEW"))).containsExactly(0L, 1L);

        clock.advance(Duration.ofMinutes(11));
        activityService.recordMemeView(memeId, viewer);
        assertThat(logs("VIEW")).isEqualTo(2L);
    }

    @Test
    @DisplayName("인기 검색어: 집계를 읽지 못하면 직전 결과를 주고(빈 결과를 5분 동안 보이지 않는다) 30초 뒤 다시 읽는다")
    void 집계_조회_실패() {
        meme("럭키비키", "f1");
        meme("킹받네", "f2");
        searchByVisitors("럭키비키", 3);
        assertThat(activityService.getPopularSearches()).extracting(PopularSearch::keyword).containsExactly("럭키비키");

        clock.advance(Duration.ofMinutes(6));
        searchCounter.failReads(true);
        assertThat(activityService.getPopularSearches()).extracting(PopularSearch::keyword).containsExactly("럭키비키");
        // 복구돼도 30초까지는 직전 결과를 쓰고, 그 뒤에 새로 읽는다
        searchCounter.failReads(false);
        searchByVisitors("킹받네", 5);
        clock.advance(Duration.ofSeconds(20));
        assertThat(activityService.getPopularSearches()).extracting(PopularSearch::keyword).containsExactly("럭키비키");
        clock.advance(Duration.ofSeconds(11));
        assertThat(activityService.getPopularSearches()).extracting(PopularSearch::keyword).containsExactly("킹받네", "럭키비키");
    }

    @Test
    @DisplayName("최근 본 밈: 최신순, 같은 문서는 한 번, 숨긴 문서는 빼고 size개까지")
    void 최근_본_밈() {
        Long first = meme("럭키비키", "d1");
        Long second = meme("킹받네", "d2");
        Long hidden = meme("숨긴말", "d3");
        Long fourth = meme("두쫀쿠", "d4");
        for (Long id : List.of(first, second, hidden, first, fourth)) {
            activityService.recordMemeView(id, viewer);
            clock.advance(Duration.ofMinutes(11));
        }
        moderationService.changeMemeVisibility(hidden, true, "hate");

        assertThat(activityService.getRecentMemes(viewer, 5)).extracting(MemeCardResponse::id)
                .containsExactly(fourth, first, second);
        assertThat(activityService.getRecentMemes(viewer, 2)).extracting(MemeCardResponse::word)
                .containsExactly("두쫀쿠", "럭키비키");
        assertThat(activityService.getRecentMemes(writer, 5)).isEmpty();
    }

    @Test
    @DisplayName("보관: 90일이 지난 기록만 지우고, 회원의 기록은 익명화 때(같은 트랜잭션) 모두 지운다")
    void 보관과_삭제() {
        Long memeId = meme("럭키비키", "e1");
        activityService.recordMemeView(memeId, viewer);
        clock.advance(Duration.ofMinutes(11));
        activityService.recordMemeView(memeId, viewer);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM user_activity_logs WHERE user_id = ? ORDER BY id", Long.class, viewer);
        jdbcTemplate.update("UPDATE user_activity_logs SET created_at = ? WHERE id = ?", now.minusDays(91), ids.get(0));
        jdbcTemplate.update("UPDATE user_activity_logs SET created_at = ? WHERE id = ?", now.minusDays(89), ids.get(1));

        assertThat(activityService.deleteExpiredRecords()).isEqualTo(1);
        assertThat(logs("VIEW")).isEqualTo(1);

        // 익명화 이벤트는 익명화와 같은 트랜잭션에서 바로 처리된다(커밋을 기다리지 않는다)
        eventPublisher.publishEvent(new MemberAnonymizedEvent(viewer));
        assertThat(logs("VIEW")).isZero();
    }
}
