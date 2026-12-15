package com.trendizm.backend.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.trendizm.backend.auth.application.port.out.external.TokenProvider;
import com.trendizm.backend.auth.support.MutableClock;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberSanctionRepository;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.entity.MemberSanction;
import com.trendizm.backend.member.domain.enums.Role;
import com.trendizm.backend.member.domain.enums.SanctionReason;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 회원 탈퇴(3.10)와 30일 안 복구. 시각은 테스트가 정하는 Clock으로 움직인다 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthWithdrawTest {

    /** 관리자가 영구 제한한 것과 같게 만든다 */
    private void suspend(Long memberId) {
        sanctionRepository.save(MemberSanction.create(
                memberId, SanctionReason.ABUSE, null, LocalDateTime.now(), null, 1L));
    }

    @TestConfiguration
    static class ClockTestConfig {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
        }
    }

    private static final Instant START = Instant.parse("2026-11-30T09:00:00Z");
    private static final String EMAIL = "withdraw@test.com";
    private static final String PASSWORD = "password123";

    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository memberRepository;
    @Autowired private MemberSanctionRepository sanctionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenProvider tokenProvider;
    @Autowired private MutableClock clock;

    private Long memberId;

    @BeforeEach
    void setUp() {
        clock.set(START);
        memberId = memberRepository.save(
                Member.create(EMAIL, passwordEncoder.encode(PASSWORD), "탈퇴회원", false)).getId();
    }

    private ResultActions withdraw(Long id, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/withdraw")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(id, "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"password": "%s"}
                        """.formatted(password)));
    }

    private ResultActions login(String path, String password) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s", "rememberMe": false}
                        """.formatted(EMAIL, password)));
    }

    private ResultActions reissue(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/reissue")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"refreshToken": "%s"}
                        """.formatted(refreshToken)));
    }

    private String refreshTokenOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.refreshToken");
    }

    private Member member() {
        return memberRepository.findById(memberId).orElseThrow();
    }

    @Test
    @DisplayName("탈퇴하면 204이고, 내 정보는 401, 탈퇴 전 기기의 재발급도 401이다")
    void 탈퇴_성공() throws Exception {
        String before = refreshTokenOf(login("/api/auth/login", PASSWORD));
        clock.advance(Duration.ofMinutes(1));

        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());

        assertThat(member().isWithdrawn()).isTrue();
        assertThat(member().getCredentialsChangedAt()).isEqualTo(START.plus(Duration.ofMinutes(1)));
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(memberId, "USER")))
                .andExpect(status().isUnauthorized());
        reissue(before).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("30일 안에 맞는 비밀번호로 로그인하면 403 MEMBER_WITHDRAWN_RESTORABLE과 남은 일수를 알려 준다")
    void 탈퇴_후_로그인_복구_안내() throws Exception {
        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());

        login("/api/auth/login", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_WITHDRAWN_RESTORABLE"))
                .andExpect(jsonPath("$.message").value(containsString("30일")));

        clock.advance(Duration.ofDays(29).plusHours(12));
        login("/api/auth/login", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("1일")));
    }

    @Test
    @DisplayName("틀린 비밀번호로는 탈퇴 여부가 드러나지 않는다(LOGIN_FAILED)")
    void 틀린_비밀번호는_숨김() throws Exception {
        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());

        login("/api/auth/login", "wrong-password").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        login("/api/auth/restore", "wrong-password").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
    }

    @Test
    @DisplayName("복구하면 다시 로그인되고 탈퇴가 취소된다. 탈퇴 전에 로그인한 기기는 여전히 다시 로그인해야 한다")
    void 복구() throws Exception {
        String before = refreshTokenOf(login("/api/auth/login", PASSWORD));
        clock.advance(Duration.ofMinutes(1));
        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());
        clock.advance(Duration.ofDays(3));

        String restored = refreshTokenOf(login("/api/auth/restore", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.member.id").value(memberId)));

        assertThat(member().isWithdrawn()).isFalse();
        login("/api/auth/login", PASSWORD).andExpect(status().isOk());
        reissue(restored).andExpect(status().isOk());
        reissue(before).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("30일이 지나면 로그인도 복구도 LOGIN_FAILED다")
    void 복구_기간_지남() throws Exception {
        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());
        clock.advance(Duration.ofDays(30).plusSeconds(1));

        login("/api/auth/login", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        login("/api/auth/restore", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        assertThat(member().isWithdrawn()).isTrue();
    }

    @Test
    @DisplayName("이용 제한 회원이 탈퇴했으면 로그인은 복구 안내 대신 403 MEMBER_SUSPENDED이고, 복구를 불러도 탈퇴가 풀리지 않는다")
    void 이용_제한_회원_복구() throws Exception {
        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());
        suspend(memberId);

        login("/api/auth/login", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));
        login("/api/auth/restore", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));
        assertThat(member().isWithdrawn()).isTrue();
    }

    @Test
    @DisplayName("탈퇴하지 않은 계정으로 복구를 부르면 그냥 로그인된다")
    void 탈퇴_안_한_계정_복구() throws Exception {
        login("/api/auth/restore", PASSWORD).andExpect(status().isOk());
        assertThat(member().isWithdrawn()).isFalse();
    }

    @Test
    @DisplayName("비밀번호가 틀리면 400, 관리자는 403 ADMIN_CANNOT_WITHDRAW, 이용 제한 회원은 403이고 탈퇴되지 않는다")
    void 탈퇴_불가() throws Exception {
        withdraw(memberId, "wrong-password").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"));

        ReflectionTestUtils.setField(member(), "role", Role.ADMIN);
        withdraw(memberId, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_CANNOT_WITHDRAW"));

        ReflectionTestUtils.setField(member(), "role", Role.USER);
        suspend(memberId);
        withdraw(memberId, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));

        assertThat(member().isWithdrawn()).isFalse();
    }

    @Test
    @DisplayName("비밀번호가 비어 있으면 400 INVALID_INPUT, 이미 탈퇴한 회원의 토큰이면 401")
    void 입력_검사와_중복_탈퇴() throws Exception {
        withdraw(memberId, "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        withdraw(memberId, PASSWORD).andExpect(status().isNoContent());
        withdraw(memberId, PASSWORD).andExpect(status().isUnauthorized());
    }
}
