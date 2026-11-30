package com.trendizm.backend.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.trendizm.backend.auth.application.port.out.RefreshTokenStore;
import com.trendizm.backend.auth.application.port.out.TokenProvider;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 비밀번호 변경(3.8)과, 바꾼 뒤 모든 기기의 재발급이 막히는지 확인한다. 시각은 테스트가 정하는 Clock으로 움직인다 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthPasswordChangeTest {

    @TestConfiguration
    static class ClockTestConfig {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.parse("2026-11-26T09:00:00Z"));
        }
    }

    private static final String EMAIL = "change@test.com";
    private static final String PASSWORD = "password123";
    private static final String NEW_PASSWORD = "newpassword456";

    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository memberRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenProvider tokenProvider;
    @Autowired private RefreshTokenStore refreshTokenStore;
    @Autowired private MutableClock clock;

    private Long memberId;

    @BeforeEach
    void setUp() {
        clock.set(Instant.parse("2026-11-26T09:00:00Z"));
        memberId = memberRepository.save(
                Member.create(EMAIL, passwordEncoder.encode(PASSWORD), "변경회원", false)).getId();
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s", "rememberMe": false}
                        """.formatted(EMAIL, password)));
    }

    private String refreshTokenOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.refreshToken");
    }

    private ResultActions reissue(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/reissue")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"refreshToken": "%s"}
                        """.formatted(refreshToken)));
    }

    private ResultActions changePassword(Long id, String current, String next) throws Exception {
        return mockMvc.perform(patch("/api/auth/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(id, "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"currentPassword": "%s", "newPassword": "%s"}
                        """.formatted(current, next)));
    }

    @Test
    @DisplayName("비밀번호를 바꾸면 204이고, 새 비밀번호로만 로그인된다")
    void 변경_성공() throws Exception {
        changePassword(memberId, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        login(NEW_PASSWORD).andExpect(status().isOk());
        login(PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        assertThat(memberRepository.findById(memberId).orElseThrow().getCredentialsChangedAt())
                .isEqualTo(Instant.parse("2026-11-26T09:00:00Z"));
    }

    @Test
    @DisplayName("바꾸기 전에 로그인한 기기는 모두 재발급이 막히고, 바꾼 뒤 새로 로그인한 기기는 재발급된다")
    void 모든_기기_로그아웃() throws Exception {
        String phone = refreshTokenOf(login(PASSWORD));
        String laptop = refreshTokenOf(login(PASSWORD));

        clock.advance(Duration.ofMinutes(5));
        changePassword(memberId, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        reissue(phone).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
        reissue(laptop).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        clock.advance(Duration.ofMinutes(1));
        String fresh = refreshTokenOf(login(NEW_PASSWORD));
        reissue(fresh).andExpect(status().isOk());
    }

    @Test
    @DisplayName("재발급을 거쳐도 처음 로그인한 시각이 이어져서, 그 뒤에 비밀번호를 바꾸면 막힌다")
    void 재발급해도_로그인_시각_유지() throws Exception {
        String first = refreshTokenOf(login(PASSWORD));
        clock.advance(Duration.ofMinutes(10));
        String reissued = refreshTokenOf(reissue(first).andExpect(status().isOk()));

        clock.advance(Duration.ofMinutes(10));
        changePassword(memberId, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        reissue(reissued).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    @DisplayName("로그인 시각이 없는 예전 토큰은 비밀번호를 바꾸기 전에는 재발급되고, 바꾼 뒤에는 막힌다")
    void 예전_토큰() throws Exception {
        String before = refreshTokenStore.issue(memberId, false, Instant.EPOCH);
        reissue(before).andExpect(status().isOk());

        String after = refreshTokenStore.issue(memberId, false, Instant.EPOCH);
        changePassword(memberId, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
        reissue(after).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("현재 비밀번호가 틀리면 400 WRONG_CURRENT_PASSWORD, 새 비밀번호가 같으면 400 SAME_AS_CURRENT_PASSWORD")
    void 비밀번호_확인_실패() throws Exception {
        changePassword(memberId, "wrong-password", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"));
        changePassword(memberId, PASSWORD, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SAME_AS_CURRENT_PASSWORD"));

        login(PASSWORD).andExpect(status().isOk());
        assertThat(memberRepository.findById(memberId).orElseThrow().getCredentialsChangedAt()).isNull();
    }

    @Test
    @DisplayName("새 비밀번호가 8자보다 짧거나 값이 비어 있으면 400 INVALID_INPUT")
    void 입력_검사() throws Exception {
        changePassword(memberId, PASSWORD, "short7!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        changePassword(memberId, "", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("새 비밀번호가 UTF-8 72바이트를 넘으면 500이 아니라 400 INVALID_INPUT (한글 25자 = 75바이트), 72바이트면 바뀐다")
    void BCrypt_바이트_한도() throws Exception {
        changePassword(memberId, PASSWORD, "가".repeat(25)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[?(@.field == 'newPassword')]").exists());
        login(PASSWORD).andExpect(status().isOk());

        changePassword(memberId, PASSWORD, "가".repeat(24)).andExpect(status().isNoContent());
        login("가".repeat(24)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("로그인할 때 72바이트를 넘는 비밀번호를 보내도 500이 아니라 401 LOGIN_FAILED")
    void 긴_비밀번호_로그인() throws Exception {
        login("가".repeat(25)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
    }

    @Test
    @DisplayName("탈퇴 회원의 토큰이면 401, 이용 제한 회원이면 403이고 비밀번호는 바뀌지 않는다")
    void 회원_상태() throws Exception {
        Member member = memberRepository.findById(memberId).orElseThrow();
        member.suspend();
        changePassword(memberId, PASSWORD, NEW_PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));

        member.withdraw();
        changePassword(memberId, PASSWORD, NEW_PASSWORD).andExpect(status().isUnauthorized());

        changePassword(999_999L, PASSWORD, NEW_PASSWORD).andExpect(status().isUnauthorized());
        assertThat(passwordEncoder.matches(PASSWORD, member.getPassword())).isTrue();
    }

    /** 테스트가 시각을 정하는 Clock */
    static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        void advance(Duration duration) {
            this.now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
