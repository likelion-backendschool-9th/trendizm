package com.trendizm.backend.activity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;

import com.trendizm.backend.activity.application.dto.ActivityPopularSearchesResponse;
import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.activity.support.InMemorySearchCounter;
import com.trendizm.backend.auth.support.MutableClock;
import com.trendizm.backend.lookup.application.port.MemeService;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 인기 검색어(#194). Redis 대신 메모리 집계를 쓰고, 시각은 MutableClock으로 정한다.
 * 인기 검색어 조회는 트랜잭션 없이(NOT_SUPPORTED) 돌아서 테스트 트랜잭션 안에서 만든 문서를 볼 수 없다.
 * 그래서 "공개 문서가 있는 단어"는 lookup in 포트를 가짜로 두고 PUBLIC_WORDS로 답한다.
 * 숨김·경고 단어를 빼는 것은 lookup의 MemeServiceTest가 검사한다
 */
@SpringBootTest
class PopularSearchTest {

    /** 공개 문서가 있는 단어(가짜 lookup이 이 단어만 있다고 답한다) */
    private static final Set<String> PUBLIC_WORDS = Set.of("럭키비키", "킹받네", "적은말");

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
    @MockitoBean private MemeService memeService;

    /** 비로그인 방문자 IP를 겹치지 않게 만든다 */
    private final AtomicInteger nextIp = new AtomicInteger();

    /** 인기 검색어 결과를 5분 동안 다시 쓰므로, 테스트마다 하루씩 넘겨 앞 테스트의 결과·집계와 섞이지 않게 한다 */
    @BeforeEach
    void setUp() {
        clock.advance(Duration.ofDays(3));
        searchCounter.clear();
        given(memeService.findWordsWithPublicMemes(anyCollection())).willAnswer(invocation -> {
            Collection<String> words = invocation.getArgument(0);
            return words.stream().filter(PUBLIC_WORDS::contains).collect(Collectors.toSet());
        });
    }

    /** 비로그인 방문자 count명(서로 다른 IP)이 검색 */
    private void searchByVisitors(String keyword, int count) {
        IntStream.range(0, count).forEach(i -> {
            int n = nextIp.incrementAndGet();
            activityService.recordSearch(keyword, null, "198.51." + (n / 250) + "." + (n % 250 + 1));
        });
    }

    @Test
    @DisplayName("인기 검색어: 고유 방문자 수 순. 같은 IP·같은 IPv6 /64 대역은 한 명, IP가 아니거나 없으면 세지 않고, "
            + "공개 문서가 없거나(lookup이 답함) 방문자가 3명 미만이면 뺀다")
    void 인기_검색어() {

        searchByVisitors("럭키비키", 4);
        // 킹받네: 같은 IP 5번(1명) + 회원 둘 + 같은 /64 대역의 IPv6 두 주소(1명) = 4명. 대역을 따로 세면 5명이 되어 1위가 된다
        IntStream.range(0, 5).forEach(i -> activityService.recordSearch("킹받네", null, "203.0.113.9"));
        activityService.recordSearch("킹받네", 101L, null);
        activityService.recordSearch("킹받네", 102L, null);
        activityService.recordSearch("킹받네", null, "2001:db8:1:2::a");
        activityService.recordSearch("킹받네", null, "2001:db8:1:2:ffff::1");
        List.of("not-an-ip", "1.2.3", "localhost", "").forEach(ip -> activityService.recordSearch("킹받네", null, ip));
        IntStream.range(0, 5).forEach(i -> activityService.recordSearch("킹받네", null, null));
        searchByVisitors("적은말", 2);
        searchByVisitors("숨긴말", 5);
        searchByVisitors("경고말", 5);
        searchByVisitors("문서없는말", 5);

        assertThat(activityService.getPopularSearches()).containsExactly(
                new ActivityPopularSearchesResponse(1, "럭키비키", 0, true),
                new ActivityPopularSearchesResponse(2, "킹받네", 0, true));
    }


    @Test
    @DisplayName("인기 검색어: 최근 24시간만 세고, 그 전 24시간 순위와 비교해 오르내림을 준다. 결과는 5분 동안 다시 쓴다")
    void 순위_변화와_캐시() {
        searchByVisitors("럭키비키", 5);
        searchByVisitors("킹받네", 3);

        clock.advance(Duration.ofHours(24));
        searchByVisitors("킹받네", 6);
        searchByVisitors("럭키비키", 3);
        assertThat(activityService.getPopularSearches()).containsExactly(
                new ActivityPopularSearchesResponse(1, "킹받네", 1, false),
                new ActivityPopularSearchesResponse(2, "럭키비키", -1, false));

        // 5분 안에는 새 검색이 있어도 같은 결과
        searchByVisitors("럭키비키", 10);
        clock.advance(Duration.ofMinutes(4));
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword)
                .containsExactly("킹받네", "럭키비키");
        clock.advance(Duration.ofMinutes(2));
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword)
                .containsExactly("럭키비키", "킹받네");
    }


    @Test
    @DisplayName("인기 검색어: 다시 계산하는 요청은 하나뿐이고, 그동안 다른 요청은 기다리지 않고 직전 결과를 받는다")
    void 다시_계산은_한_번() throws Exception {
        searchByVisitors("럭키비키", 3);
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("럭키비키");

        searchByVisitors("킹받네", 5);
        clock.advance(Duration.ofMinutes(6));
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger reads = new AtomicInteger();
        searchCounter.beforeRead(() -> {
            if (reads.getAndIncrement() == 0) {
                reading.countDown();
                await(release);
            }
        });
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<List<ActivityPopularSearchesResponse>> first = executor.submit(activityService::getPopularSearches);
            assertThat(reading.await(5, TimeUnit.SECONDS)).isTrue();
            // 첫 요청이 다시 계산하는 중: 다른 요청은 직전 결과를 바로 받는다
            assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("럭키비키");
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("킹받네", "럭키비키");
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }


    @Test
    @DisplayName("인기 검색어: 집계를 읽지 못하면 직전 결과를 주고(빈 결과를 5분 동안 보이지 않는다) 30초 뒤 다시 읽는다")
    void 집계_조회_실패() {
        searchByVisitors("럭키비키", 3);
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("럭키비키");

        clock.advance(Duration.ofMinutes(6));
        searchCounter.failReads(true);
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("럭키비키");
        // 복구돼도 30초까지는 직전 결과를 쓰고, 그 뒤에 새로 읽는다
        searchCounter.failReads(false);
        searchByVisitors("킹받네", 5);
        clock.advance(Duration.ofSeconds(20));
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("럭키비키");
        clock.advance(Duration.ofSeconds(11));
        assertThat(activityService.getPopularSearches()).extracting(ActivityPopularSearchesResponse::keyword).containsExactly("킹받네", "럭키비키");
    }


    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
