package com.trendizm.backend.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.trendizm.backend.auth.application.port.in.PasswordResetServiceImpl;
import com.trendizm.backend.auth.application.port.out.TokenProvider;
import com.trendizm.backend.auth.support.InMemoryEmailVerificationStore;
import com.trendizm.backend.auth.support.InMemoryPasswordResetStore;
import com.trendizm.backend.auth.support.MutableClock;
import com.trendizm.backend.auth.support.RecordingVerificationMailSender;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberSanctionRepository;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.entity.MemberSanction;
import com.trendizm.backend.member.domain.enums.SanctionReason;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 비밀번호 찾기(3.9): 링크 받기 → 새 비밀번호 저장. 메일은 RecordingVerificationMailSender가 기록만 한다.
 * 링크 받기는 트랜잭션 밖에서 돌고 메일은 다른 스레드에서 보내므로 @Transactional을 붙이지 않고, 끝나면 회원 테이블을 비운다.
 * 회원 상태(정상·이용 제한·탈퇴·없음)와, 링크를 받은 뒤 상태가 바뀌는 경우(재요청·마이페이지 변경·탈퇴·동시 제출)를 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetTest {

    private static final Instant START = Instant.parse("2026-12-04T03:00:00Z");
    private static final String EMAIL = "reset@test.com";
    private static final String PASSWORD = "password123";
    private static final String NEW_PASSWORD = "newpassword456";

    @TestConfiguration
    static class ClockTestConfig {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository memberRepository;
    @Autowired private MemberSanctionRepository sanctionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenProvider tokenProvider;
    @Autowired private InMemoryPasswordResetStore store;
    @Autowired private InMemoryEmailVerificationStore sendCounter;
    @Autowired private RecordingVerificationMailSender mailSender;
    @Autowired private PasswordResetServiceImpl passwordResetServiceImpl;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MutableClock clock;

    private Long memberId;

    @BeforeEach
    void setUp() {
        clock.set(START);
        store.clear();
        sendCounter.clear();
        mailSender.clear();
        memberId = memberRepository.save(
                Member.create(EMAIL, passwordEncoder.encode(PASSWORD), "재설정회원", false)).getId();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM member_sanctions");
        jdbcTemplate.update("DELETE FROM users");
    }

    private ResultActions requestFrom(String ip, String email) throws Exception {
        ResultActions result = mockMvc.perform(post("/api/auth/password-reset")
                .header("X-Real-IP", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(email)));
        awaitMail();
        return result;
    }

    private ResultActions request(String email) throws Exception {
        ResultActions result = mockMvc.perform(post("/api/auth/password-reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(email)));
        awaitMail();
        return result;
    }

    private ResultActions confirm(String token, String newPassword) throws Exception {
        return mockMvc.perform(post("/api/auth/password-reset/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"%s\", \"newPassword\": \"%s\"}".formatted(token, newPassword)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\", \"rememberMe\": false}".formatted(email, password)));
    }

    private ResultActions reissue(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/reissue")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\": \"%s\"}".formatted(refreshToken)));
    }

    /** 링크를 받고 메일에 담긴 토큰을 돌려준다 */
    private String requestToken(String email) throws Exception {
        request(email).andExpect(status().isNoContent());
        String token = mailSender.lastResetToken(email.strip().toLowerCase());
        assertThat(token).as("재설정 메일이 가야 한다").isNotNull();
        return token;
    }

    /** 메일은 다른 스레드에서 보내므로 끝나기를 기다린다 */
    private void awaitMail() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!passwordResetServiceImpl.isIdle()) {
            assertThat(System.nanoTime()).as("메일 발송이 5초 안에 끝나야 한다").isLessThan(deadline);
            Thread.sleep(10);
        }
    }

    private void suspend(Long id) {
        sanctionRepository.save(MemberSanction.create(id, SanctionReason.ABUSE, null, LocalDateTime.now(), null, 1L));
    }

    private void withdraw(Long id) {
        Member member = memberRepository.findById(id).orElseThrow();
        member.withdraw(clock.instant());
        memberRepository.save(member);
    }

    @Test
    @DisplayName("링크를 받아 새 비밀번호를 저장하면 새 비밀번호로만 로그인되고, 그 전에 로그인한 기기는 재발급이 막힌다")
    void 재설정_성공() throws Exception {
        String before = JsonPath.read(login(EMAIL, PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.refreshToken");
        clock.advance(Duration.ofMinutes(1));
        String token = requestToken(EMAIL);
        assertThat(token).hasSizeGreaterThanOrEqualTo(40);

        clock.advance(Duration.ofMinutes(5));
        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());

        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
        login(EMAIL, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        reissue(before).andExpect(status().isUnauthorized());
        assertThat(memberRepository.findById(memberId).orElseThrow().getCredentialsChangedAt())
                .isEqualTo(START.plus(Duration.ofMinutes(6)));
    }

    @Test
    @DisplayName("대소문자가 달라도 같은 계정으로 보고 보낸다")
    void 이메일_표준화() throws Exception {
        request("Reset@Test.COM").andExpect(status().isNoContent());
        assertThat(mailSender.lastResetToken(EMAIL)).isNotNull();
    }

    @Test
    @DisplayName("가입하지 않은 이메일도 204로 같고 메일은 가지 않는다. 대기 시간·횟수는 똑같이 걸린다")
    void 없는_이메일() throws Exception {
        request("nobody@test.com").andExpect(status().isNoContent());

        assertThat(mailSender.lastResetToken("nobody@test.com")).isNull();
        assertThat(store.dailyRequests("nobody@test.com")).isEqualTo(1);
        request("nobody@test.com").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_COOLDOWN"));
    }

    @Test
    @DisplayName("탈퇴한 회원(복구 기간 안)에게는 보내지 않고 응답은 같다")
    void 탈퇴_회원() throws Exception {
        withdraw(memberId);

        request(EMAIL).andExpect(status().isNoContent());
        assertThat(mailSender.lastResetToken(EMAIL)).isNull();
    }

    @Test
    @DisplayName("이용 제한 회원도 재설정할 수 있다. 바꾼 비밀번호로 로그인하면 제한 안내(403)를 본다")
    void 이용_제한_회원() throws Exception {
        suspend(memberId);
        String token = requestToken(EMAIL);

        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
        login(EMAIL, NEW_PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));
    }

    @Test
    @DisplayName("가입 인증번호와 IP별 하루 수를 함께 센다. 넘으면 계정이 있든 없든 같은 429 MAIL_IP_LIMIT이고 이메일의 하루 수는 쓰지 않는다")
    void IP별_하루_한도() throws Exception {
        String today = LocalDate.ofInstant(START, ZoneId.of("Asia/Seoul")).toString();
        for (int i = 0; i < 49; i++) {
            sendCounter.incrementIpDailySends("203.0.113.7", today);
        }
        requestFrom("203.0.113.7", EMAIL).andExpect(status().isNoContent());
        String sent = mailSender.lastResetToken(EMAIL);
        assertThat(sent).isNotNull();

        requestFrom("203.0.113.7", "nobody@test.com")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("MAIL_IP_LIMIT"));
        store.clearCooldown(EMAIL);
        requestFrom("203.0.113.7", EMAIL)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("MAIL_IP_LIMIT"));
        assertThat(store.dailyRequests("nobody@test.com")).isZero();
        assertThat(sendCounter.ipSends("203.0.113.7")).isEqualTo(50);
        assertThat(store.dailyRequests(EMAIL)).isEqualTo(1);
        assertThat(mailSender.lastResetToken(EMAIL)).isEqualTo(sent);

        // 다른 IP는 영향을 받지 않는다
        store.clearCooldown(EMAIL);
        requestFrom("198.51.100.2", EMAIL).andExpect(status().isNoContent());

        // 계정이 없는 이메일도 계정이 있을 때와 똑같이 IP 수를 쓴다(세는 법으로 가입 여부가 드러나지 않게)
        store.clearCooldown("nobody@test.com");
        requestFrom("192.0.2.1", "nobody@test.com").andExpect(status().isNoContent());
        assertThat(sendCounter.ipSends("192.0.2.1")).isEqualTo(1);
    }

    @Test
    @DisplayName("1분 안에 다시 요청하면 429, 하루 5번을 넘으면 429 PASSWORD_RESET_LIMIT")
    void 요청_제한() throws Exception {
        request(EMAIL).andExpect(status().isNoContent());
        request(EMAIL).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_COOLDOWN"));

        for (int i = 2; i <= 5; i++) {
            store.clearCooldown(EMAIL);
            request(EMAIL).andExpect(status().isNoContent());
        }
        store.clearCooldown(EMAIL);
        request(EMAIL).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_LIMIT"));
    }

    @Test
    @DisplayName("같은 링크는 한 번만 쓸 수 있다")
    void 한_번만() throws Exception {
        String token = requestToken(EMAIL);

        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
        confirm(token, "another789pw").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("없는 토큰이면 400 PASSWORD_RESET_TOKEN_INVALID")
    void 없는_토큰() throws Exception {
        confirm("not-a-real-token", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("다시 요청하면 앞의 링크는 쓸 수 없고 새 링크만 된다")
    void 재요청() throws Exception {
        String first = requestToken(EMAIL);
        store.clearCooldown(EMAIL);
        String second = requestToken(EMAIL);

        confirm(first, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
        confirm(second, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("링크를 받은 뒤 마이페이지에서 비밀번호를 바꿨으면 그 링크는 쓸 수 없다")
    void 받은_뒤_비밀번호_변경() throws Exception {
        String token = requestToken(EMAIL);
        clock.advance(Duration.ofMinutes(3));
        mockMvc.perform(patch("/api/auth/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(memberId, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\": \"%s\", \"newPassword\": \"mine789pw\"}".formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        clock.advance(Duration.ofMinutes(1));
        confirm(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
        login(EMAIL, "mine789pw").andExpect(status().isOk());
    }

    @Test
    @DisplayName("링크를 받은 뒤 탈퇴했으면 쓸 수 없다")
    void 받은_뒤_탈퇴() throws Exception {
        String token = requestToken(EMAIL);
        clock.advance(Duration.ofMinutes(1));
        withdraw(memberId);

        confirm(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("링크를 받은 뒤 탈퇴했다가 복구했어도 그 링크는 쓸 수 없다(탈퇴가 모든 로그인을 끊은 것과 같게)")
    void 받은_뒤_탈퇴_후_복구() throws Exception {
        String token = requestToken(EMAIL);
        clock.advance(Duration.ofMinutes(1));
        withdraw(memberId);
        jdbcTemplate.update("UPDATE users SET deleted_at = NULL WHERE id = ?", memberId);

        confirm(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
        login(EMAIL, PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("같은 링크로 동시에 두 번 제출해도 하나만 성공한다")
    void 동시_제출() throws Exception {
        String token = requestToken(EMAIL);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String password : List.of(NEW_PASSWORD, "another789pw")) {
                results.add(pool.submit(() -> {
                    start.await();
                    return confirm(token, password).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(10, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsExactlyInAnyOrder(204, 400);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("메일을 보내지 못하면 서버 전체 발송 수만 되돌린다. 이메일별 대기 시간·횟수는 그대로(계정 없는 이메일과 같게)")
    void 발송_실패() throws Exception {
        String today = "2026-12-04";
        mailSender.failNext();
        request(EMAIL).andExpect(status().isNoContent());

        assertThat(sendCounter.globalSends(today)).isZero();
        assertThat(store.dailyRequests(EMAIL)).isEqualTo(1);
        // 계정이 없는 이메일처럼 1분 안의 재요청은 429다(여기서 갈리면 가입 여부가 드러난다)
        request(EMAIL).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_COOLDOWN"));
    }

    @Test
    @DisplayName("다시 요청한 메일이 실패하면 이미 받은 앞의 링크는 그대로 쓸 수 있다")
    void 발송_실패해도_앞의_링크는_유지() throws Exception {
        String first = requestToken(EMAIL);
        store.clearCooldown(EMAIL);
        mailSender.failNext();
        request(EMAIL).andExpect(status().isNoContent());

        confirm(first, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("메일은 나갔는데 최신 표시(Redis)가 한 번 실패하면 다시 시도해서 링크를 쓸 수 있고, 발송 수는 되돌리지 않는다")
    void 최신_표시_한_번_실패() throws Exception {
        store.failMarkLatest(1);
        String token = requestToken(EMAIL);

        assertThat(sendCounter.globalSends("2026-12-04")).isEqualTo(1);
        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("최신 표시가 계속 실패해도 실제로 보낸 메일이라 발송 수는 되돌리지 않는다")
    void 최신_표시_계속_실패() throws Exception {
        store.failMarkLatest(2);
        String token = requestToken(EMAIL);

        assertThat(sendCounter.globalSends("2026-12-04")).isEqualTo(1);
        confirm(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("관리자 계정도 재설정할 수 있다")
    void 관리자() throws Exception {
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", memberId);
        String token = requestToken(EMAIL);

        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("익명화된 회원은 원래 이메일로 찾을 수 없어 메일이 가지 않고, 응답은 같다")
    void 익명화_회원() throws Exception {
        Member member = memberRepository.findById(memberId).orElseThrow();
        member.withdraw(clock.instant());
        member.anonymize(clock.instant());
        memberRepository.save(member);

        request(EMAIL).andExpect(status().isNoContent());
        assertThat(mailSender.lastResetToken(EMAIL)).isNull();
    }

    @Test
    @DisplayName("링크를 받은 뒤 익명화됐으면 쓸 수 없다")
    void 받은_뒤_익명화() throws Exception {
        String token = requestToken(EMAIL);
        clock.advance(Duration.ofMinutes(1));
        Member member = memberRepository.findById(memberId).orElseThrow();
        member.withdraw(clock.instant());
        member.anonymize(clock.instant());
        memberRepository.save(member);

        confirm(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("서버 전체 하루 발송 상한에 닿으면 보내지 않고 응답은 같다(가입 메일과 같이 센다)")
    void 전체_상한() throws Exception {
        String today = "2026-12-04";
        for (int i = 0; i < 400; i++) {
            sendCounter.incrementGlobalDailySends(today);
        }

        request(EMAIL).andExpect(status().isNoContent());
        assertThat(mailSender.lastResetToken(EMAIL)).isNull();
        assertThat(sendCounter.globalSends(today)).isEqualTo(400);
    }

    @Test
    @DisplayName("새 비밀번호 규칙은 가입과 같다(8자 미만이면 400)")
    void 비밀번호_규칙() throws Exception {
        String token = requestToken(EMAIL);

        confirm(token, "short").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        // 규칙 오류로는 토큰을 쓰지 않는다
        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }
}
