package com.trendizm.backend.member.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

/**
 * 탈퇴 30일 뒤 익명화할 때 사용자화 정보(연령대·성별 등)도 지우는지 (#142).
 * 익명화는 회원마다 트랜잭션이 따로라서 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@Sql(statements = {"DELETE FROM user_profile_values", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemberFurtherAnonymizeTest {

    private static final Instant NOW = Instant.parse("2026-12-04T19:00:00Z");

    @Autowired private MemberService memberService;
    @Autowired private MemberFurtherService furtherService;
    @Autowired private MemberRepository memberRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    /** 첫 질문의 첫 선택지 하나를 고른 회원. withdrawnDays가 null이면 활동 중 */
    private Long memberWithAnswer(String name, Integer withdrawnDays) {
        Long id = memberRepository.save(Member.create(name + "@test.com", "encoded", name, false)).getId();
        Long firstOption = furtherService.getFurther(id).questions().getFirst().options().getFirst().id();
        furtherService.saveFurther(id, List.of(firstOption));
        if (withdrawnDays != null) {
            Member member = memberRepository.findById(id).orElseThrow();
            member.withdraw(NOW.minus(Duration.ofDays(withdrawnDays)));
            memberRepository.save(member);
        }
        return id;
    }

    private long answers(Long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profile_values WHERE user_id = ?",
                Long.class, userId);
    }

    @Test
    @DisplayName("탈퇴 30일이 지나 익명화한 회원의 답만 지우고, 복구 기간인 회원과 활동 중인 회원의 답은 남긴다")
    void 익명화하면_답도_지운다() {
        Long expired = memberWithAnswer("expired", 31);
        Long recent = memberWithAnswer("recent", 29);
        Long active = memberWithAnswer("active", null);

        assertThat(memberService.anonymizeExpiredWithdrawals(NOW)).isEqualTo(1);

        assertThat(answers(expired)).isZero();
        assertThat(answers(recent)).isEqualTo(1);
        assertThat(answers(active)).isEqualTo(1);
    }
}
