package com.trendizm.backend.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.trendizm.backend.auth.application.port.out.external.TokenProvider;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 비밀번호를 확인한 뒤 저장하기 전에 다른 요청(비밀번호 찾기, 다른 기기의 변경)이 비밀번호를 바꾼 경우.
 * 옛 비밀번호로 확인한 변경·탈퇴는 저장되지 않아야 한다. 커밋이 필요해서 @Transactional을 붙이지 않고 끝나면 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CredentialChangeRaceTest {

    private static final String PASSWORD = "password123";

    @Autowired private MockMvc mockMvc;
    /** 확인과 저장 사이에 다른 요청을 끼워 넣으려고 감싼다. 따로 정하지 않은 호출은 실제 메서드로 간다 */
    @MockitoSpyBean private MemberService memberService;
    @Autowired private MemberRepository memberRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenProvider tokenProvider;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long memberId;
    private String verified;

    @BeforeEach
    void setUp() {
        verified = passwordEncoder.encode(PASSWORD);
        memberId = memberRepository.save(Member.create("race-pw@test.com", verified, "비번경쟁", false)).getId();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", memberId);
    }

    private String password() {
        return memberRepository.findById(memberId).orElseThrow().getPassword();
    }

    @Test
    @DisplayName("확인한 뒤 비밀번호 찾기로 비밀번호가 바뀌면, 옛 비밀번호로 확인한 변경은 저장되지 않는다")
    void 변경_사이에_재설정() {
        assertThat(memberService.changePassword(memberId, verified, "reset-encoded", Instant.now())).isTrue();

        assertThat(memberService.changePassword(memberId, verified, "mine-encoded", Instant.now())).isFalse();
        assertThat(password()).isEqualTo("reset-encoded");
    }

    @Test
    @DisplayName("확인한 뒤 비밀번호가 바뀌면, 옛 비밀번호로 확인한 탈퇴는 하지 않는다")
    void 탈퇴_사이에_재설정() {
        memberService.changePassword(memberId, verified, "reset-encoded", Instant.now());

        assertThat(memberService.withdraw(memberId, verified, Instant.now())).isFalse();
        assertThat(memberRepository.findById(memberId).orElseThrow().isWithdrawn()).isFalse();
    }

    @Test
    @DisplayName("같은 트랜잭션에서 미리 읽은 회원이 옛 비밀번호로 남아 있어도, 탈퇴는 DB의 현재 비밀번호로 판단한다")
    void 미리_읽은_엔티티() {
        Boolean withdrawn = transactionTemplate.execute(status -> {
            memberRepository.findById(memberId).orElseThrow();
            // 다른 요청의 비밀번호 변경이 먼저 커밋된다
            CompletableFuture.runAsync(() ->
                    memberService.changePassword(memberId, verified, "reset-encoded", Instant.now())).join();
            return memberService.withdraw(memberId, verified, Instant.now());
        });

        assertThat(withdrawn).isFalse();
        assertThat(memberRepository.findById(memberId).orElseThrow().isWithdrawn()).isFalse();
    }

    @Test
    @DisplayName("이미 탈퇴한 회원은 다시 탈퇴하지 않는다(탈퇴 시각이 바뀌지 않는다)")
    void 이미_탈퇴() {
        assertThat(memberService.withdraw(memberId, verified, Instant.now().minusSeconds(60))).isTrue();
        var first = memberRepository.findById(memberId).orElseThrow().getCredentialsChangedAt();

        assertThat(memberService.withdraw(memberId, verified, Instant.now())).isFalse();
        assertThat(memberRepository.findById(memberId).orElseThrow().getCredentialsChangedAt()).isEqualTo(first);
    }

    @Test
    @DisplayName("같은 현재 비밀번호로 두 기기에서 동시에 바꾸면 하나만 저장되고 다른 하나는 400 WRONG_CURRENT_PASSWORD")
    void 동시_변경() throws Exception {
        String bearer = "Bearer " + tokenProvider.createAccessToken(memberId, "USER");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (String next : List.of("phone12345", "laptop6789")) {
                results.add(pool.submit(() -> {
                    start.await();
                    var response = mockMvc.perform(patch("/api/auth/password")
                                    .header(HttpHeaders.AUTHORIZATION, bearer)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"currentPassword\": \"%s\", \"newPassword\": \"%s\"}"
                                            .formatted(PASSWORD, next)))
                            .andReturn().getResponse();
                    return response.getStatus() + (response.getStatus() == 400
                            ? ":" + response.getContentAsString().replaceAll(".*\"code\":\"([A-Z_]+)\".*", "$1") : "");
                }));
            }
            start.countDown();
            List<String> statuses = new ArrayList<>();
            for (Future<String> result : results) {
                statuses.add(result.get(20, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsExactlyInAnyOrder("204", "400:WRONG_CURRENT_PASSWORD");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("비밀번호 찾기로 바꾼 뒤에는 옛 비밀번호로 탈퇴할 수 없다(API, 회귀 방지: 요청 전에 바꿔서 현재 비밀번호 확인 단계에서 막힌다)")
    void 재설정_후_옛_비밀번호로_탈퇴() throws Exception {
        memberService.changePassword(memberId, verified, passwordEncoder.encode("resetpw999"), Instant.now());

        int status = mockMvc.perform(post("/api/auth/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(memberId, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\": \"%s\"}".formatted(PASSWORD)))
                .andReturn().getResponse().getStatus();
        assertThat(status).isEqualTo(400);
        assertThat(memberRepository.findById(memberId).orElseThrow().isWithdrawn()).isFalse();
    }

    /** 다른 요청이 탈퇴시키고 커밋한다. 확인을 마친 요청과 다른 트랜잭션이어야 해서 다른 스레드에서 한다 */
    private void withdrawnByAnotherRequest() {
        CompletableFuture.runAsync(() -> jdbcTemplate.update(
                "UPDATE users SET deleted_at = CURRENT_TIMESTAMP WHERE id = ?", memberId)).join();
    }

    private int request(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("비밀번호를 확인한 뒤 저장하기 전에 탈퇴했으면, 탈퇴 요청은 401이고 처음 탈퇴만 남는다")
    void 탈퇴_확인_뒤_탈퇴() throws Exception {
        doAnswer(invocation -> {
            withdrawnByAnotherRequest();
            return invocation.callRealMethod();
        }).when(memberService).withdraw(eq(memberId), anyString(), any());

        int status = request(post("/api/auth/withdraw")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(memberId, "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\": \"%s\"}".formatted(PASSWORD)));

        assertThat(status).isEqualTo(401);
        assertThat(memberRepository.findById(memberId).orElseThrow().getCredentialsChangedAt()).isNull();
    }

    @Test
    @DisplayName("현재 비밀번호를 확인한 뒤 저장하기 전에 탈퇴했으면, 비밀번호 변경은 401이고 비밀번호는 그대로다")
    void 변경_확인_뒤_탈퇴() throws Exception {
        doAnswer(invocation -> {
            withdrawnByAnotherRequest();
            return invocation.callRealMethod();
        }).when(memberService).changePassword(eq(memberId), anyString(), anyString(), any());

        int status = request(patch("/api/auth/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createAccessToken(memberId, "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\": \"%s\", \"newPassword\": \"newpass9999\"}".formatted(PASSWORD)));

        assertThat(status).isEqualTo(401);
        assertThat(password()).isEqualTo(verified);
    }

    @Test
    @DisplayName("비밀번호 변경·탈퇴는 회원의 수정 시각도 바꾼다(일괄 UPDATE라 자동으로 채워지지 않는다)")
    void 수정_시각() {
        var before = memberRepository.findById(memberId).orElseThrow().getUpdatedAt();
        Instant changedAt = Instant.now().plusSeconds(60);
        memberService.changePassword(memberId, verified, "next-encoded", changedAt);
        var afterChange = memberRepository.findById(memberId).orElseThrow().getUpdatedAt();
        assertThat(afterChange).isAfter(before);

        memberService.withdraw(memberId, "next-encoded", changedAt.plusSeconds(60));
        assertThat(memberRepository.findById(memberId).orElseThrow().getUpdatedAt()).isAfter(afterChange);
    }
}
