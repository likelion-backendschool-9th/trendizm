package com.trendizm.backend.activity.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.activity.support.InMemoryActivityDedupStore;
import com.trendizm.backend.activity.support.InMemorySearchCounter;
import com.trendizm.backend.auth.support.MutableClock;
import com.trendizm.backend.lookup.application.dto.ActivityMeRecentMemesResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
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

/** 활동 기록과 최근 본 밈(#194). 인기 검색어는 PopularSearchTest. Redis 대신 메모리 저장소를 쓰고, 시각은 MutableClock으로 정한다 */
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

    private long logs(String action) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_activity_logs WHERE user_id = ? AND action = ?",
                Long.class, viewer, action);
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

        assertThat(activityService.getRecentMemes(viewer, 5)).extracting(ActivityMeRecentMemesResponse::id)
                .containsExactly(fourth, first, second);
        assertThat(activityService.getRecentMemes(viewer, 2)).extracting(ActivityMeRecentMemesResponse::word)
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
