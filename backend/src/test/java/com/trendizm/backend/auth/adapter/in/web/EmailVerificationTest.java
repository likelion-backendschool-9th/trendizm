package com.trendizm.backend.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.trendizm.backend.auth.support.InMemoryEmailVerificationStore;
import com.trendizm.backend.auth.support.RecordingVerificationMailSender;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 가입 전 이메일 인증: 번호 받기 → 확인 → 가입 (메일은 RecordingVerificationMailSender가 기록만 한다).
 * 번호 받기는 메일을 보내는 동안 DB 연결을 쥐지 않으려고 트랜잭션 밖에서 돈다. 테스트 트랜잭션 안에서 저장한 회원은
 * 그쪽에서 보이지 않으므로 @Transactional을 붙이지 않고, 테스트가 끝나면 회원 테이블을 비운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Sql(statements = "DELETE FROM users", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class EmailVerificationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private InMemoryEmailVerificationStore store;

    @Autowired
    private RecordingVerificationMailSender mailSender;

    @BeforeEach
    void setUp() {
        store.clear();
        mailSender.clear();
        memberRepository.save(Member.create("member@test.com", "encoded-password", "테스트회원", false));
    }

    private ResultActions send(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/email-verification")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(email)));
    }

    /** proxy가 넘긴 IP(X-Real-IP)를 달고 요청한다 */
    private ResultActions sendFrom(String ip, String email) throws Exception {
        return mockMvc.perform(post("/api/auth/email-verification")
                .header("X-Real-IP", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(email)));
    }

    private ResultActions confirm(String email, String code) throws Exception {
        return mockMvc.perform(post("/api/auth/email-verification/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"code\": \"%s\"}".formatted(email, code)));
    }

    /** 번호를 확인하고 받은 가입 토큰 */
    private String confirmToken(String email, String code) throws Exception {
        String body = confirm(email, code).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.verificationToken");
    }

    private ResultActions signup(String email, String token) throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "password123", "nickname": "새회원",
                         "agreeTerms": true, "agreePrivacy": true, "marketingAgreed": false,
                         "emailVerificationToken": %s}
                        """.formatted(email, token == null ? "null" : "\"" + token + "\"")));
    }

    /** 받은 번호와 다른 6자리 번호 */
    private static String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test
    @DisplayName("번호를 받아 확인하면 가입할 수 있다. 대소문자가 달라도 같은 이메일로 본다")
    void 인증_후_가입() throws Exception {
        send("New@Test.com").andExpect(status().isNoContent());
        String code = mailSender.lastCode("new@test.com");
        assertThat(code).matches("\\d{6}");

        String token = confirmToken("new@test.com", code);
        assertThat(token).hasSizeGreaterThanOrEqualTo(40);
        signup("NEW@test.com", token).andExpect(status().isCreated());

        assertThat(memberRepository.findByEmail("new@test.com")).isPresent();
    }

    @Test
    @DisplayName("번호를 받기만 하고 확인하지 않으면 가입할 수 없다")
    void 확인_전에는_가입_불가() throws Exception {
        send("new@test.com").andExpect(status().isNoContent());

        signup("new@test.com", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
    }

    @Test
    @DisplayName("이미 가입한 이메일이면 메일을 보내지 않고 409 EMAIL_ALREADY_REGISTERED")
    void 가입한_이메일() throws Exception {
        send("Member@Test.com")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
        assertThat(mailSender.lastCode("member@test.com")).isNull();
    }

    @Test
    @DisplayName("1분 안에 다시 요청하면 429 EMAIL_CODE_COOLDOWN")
    void 재발송_대기() throws Exception {
        send("new@test.com").andExpect(status().isNoContent());

        send("new@test.com")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("EMAIL_CODE_COOLDOWN"));
    }

    @Test
    @DisplayName("한 이메일로 하루 5번까지만 받을 수 있다")
    void 하루_발송_한도() throws Exception {
        for (int i = 0; i < 5; i++) {
            send("new@test.com").andExpect(status().isNoContent());
            store.clearCooldown("new@test.com");
        }

        send("new@test.com")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("EMAIL_SEND_LIMIT"));
    }

    @Test
    @DisplayName("다른 사람이 받은 인증으로는 가입할 수 없다: 토큰이 없거나 틀리면 400 EMAIL_NOT_VERIFIED")
    void 토큰_없거나_틀림() throws Exception {
        send("new@test.com");
        String token = confirmToken("new@test.com", mailSender.lastCode("new@test.com"));

        signup("new@test.com", null).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        signup("new@test.com", "x" + token).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        assertThat(memberRepository.findByEmail("new@test.com")).isEmpty();

        signup("new@test.com", token).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("다시 인증하면 앞에서 받은 토큰은 쓸 수 없다")
    void 다시_인증하면_앞_토큰_무효() throws Exception {
        send("new@test.com");
        String first = confirmToken("new@test.com", mailSender.lastCode("new@test.com"));
        store.clearCooldown("new@test.com");
        send("new@test.com");
        String second = confirmToken("new@test.com", mailSender.lastCode("new@test.com"));

        signup("new@test.com", first).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        signup("new@test.com", second).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("틀리면 남은 횟수를 알려 주고, 5번 틀리면 번호가 지워져 맞는 번호도 쓸 수 없다")
    void 틀린_번호() throws Exception {
        send("new@test.com");
        String code = mailSender.lastCode("new@test.com");

        confirm("new@test.com", wrong(code))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_CODE_MISMATCH"))
                .andExpect(jsonPath("$.message").value("인증번호가 맞지 않아요. 4번 더 입력할 수 있어요."));
        for (int i = 0; i < 3; i++) {
            confirm("new@test.com", wrong(code)).andExpect(jsonPath("$.code").value("EMAIL_CODE_MISMATCH"));
        }
        confirm("new@test.com", wrong(code)).andExpect(jsonPath("$.code").value("EMAIL_CODE_EXPIRED"));

        confirm("new@test.com", code)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_CODE_EXPIRED"));
        assertThat(store.isVerified("new@test.com")).isFalse();
    }

    @Test
    @DisplayName("다시 받으면 앞의 번호는 쓸 수 없다")
    void 다시_받은_번호만_유효() throws Exception {
        send("new@test.com");
        String first = mailSender.lastCode("new@test.com");
        store.clearCooldown("new@test.com");
        send("new@test.com");
        String second = mailSender.lastCode("new@test.com");

        if (!first.equals(second)) {
            confirm("new@test.com", first).andExpect(jsonPath("$.code").value("EMAIL_CODE_MISMATCH"));
        }
        confirm("new@test.com", second).andExpect(status().isOk());
    }

    @Test
    @DisplayName("번호를 받지 않고 확인하면 400 EMAIL_CODE_EXPIRED, 6자리 숫자가 아니면 400 INVALID_INPUT")
    void 번호_없음과_형식_오류() throws Exception {
        confirm("new@test.com", "123456")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_CODE_EXPIRED"));
        confirm("new@test.com", "12ab")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value("code"));
    }

    @Test
    @DisplayName("메일을 보내지 못하면 503이고, 하루 횟수도 쓰지 않은 것으로 되돌려 바로 다시 요청할 수 있다")
    void 메일_발송_실패() throws Exception {
        mailSender.failNext();
        send("new@test.com")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("EMAIL_SEND_FAILED"));
        assertThat(store.findCodeHash("new@test.com")).isEmpty();
        assertThat(store.dailySends("new@test.com")).isZero();

        send("new@test.com").andExpect(status().isNoContent());
        assertThat(store.dailySends("new@test.com")).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 IP에서는 하루 50번까지 받을 수 있고, 넘으면 429 MAIL_IP_LIMIT. 막힌 요청은 이메일의 하루 수를 쓰지 않는다")
    void IP별_하루_한도() throws Exception {
        for (int i = 0; i < 50; i++) {
            sendFrom("203.0.113.7", "user" + i + "@test.com").andExpect(status().isNoContent());
        }

        sendFrom("203.0.113.7", "late@test.com")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("MAIL_IP_LIMIT"));
        assertThat(store.dailySends("late@test.com")).isZero();
        assertThat(store.ipSends("203.0.113.7")).isEqualTo(50);

        // 다른 IP는 영향을 받지 않는다
        store.clearCooldown("late@test.com");
        sendFrom("198.51.100.2", "late@test.com").andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("이메일의 하루 한도에 막히면 IP 수도 쓰지 않은 것으로 한다")
    void 이메일_한도에_막히면_IP_수_되돌림() throws Exception {
        for (int i = 0; i < 5; i++) {
            sendFrom("203.0.113.7", "new@test.com").andExpect(status().isNoContent());
            store.clearCooldown("new@test.com");
        }
        sendFrom("203.0.113.7", "new@test.com")
                .andExpect(jsonPath("$.code").value("EMAIL_SEND_LIMIT"));
        assertThat(store.ipSends("203.0.113.7")).isEqualTo(5);
    }

    @Test
    @DisplayName("메일을 보내지 못하면 IP 수도 되돌린다")
    void 발송_실패면_IP_수_되돌림() throws Exception {
        mailSender.failNext();
        sendFrom("203.0.113.7", "new@test.com").andExpect(status().isServiceUnavailable());
        assertThat(store.ipSends("203.0.113.7")).isZero();
    }

    @Test
    @DisplayName("IPv6는 같은 /64 대역을 한 IP로 센다")
    void IPv6는_64대역으로_셈() throws Exception {
        sendFrom("2001:db8:1:2::1", "a@test.com").andExpect(status().isNoContent());
        sendFrom("2001:db8:1:2:ffff::9", "b@test.com").andExpect(status().isNoContent());
        sendFrom("2001:db8:1:3::1", "c@test.com").andExpect(status().isNoContent());
        assertThat(store.ipSends("20010db800010002::/64")).isEqualTo(2);
        assertThat(store.ipSends("20010db800010003::/64")).isEqualTo(1);
    }

    @Test
    @DisplayName("IP 제한에 막히면 이메일 대기 시간을 풀어 다른 네트워크로 바로 받을 수 있다")
    void IP_제한이면_대기_시간_풀림() throws Exception {
        for (int i = 0; i < 50; i++) {
            sendFrom("203.0.113.7", "user" + i + "@test.com").andExpect(status().isNoContent());
        }
        sendFrom("203.0.113.7", "new@test.com").andExpect(jsonPath("$.code").value("MAIL_IP_LIMIT"));
        sendFrom("198.51.100.2", "new@test.com").andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("IP 헤더가 없거나 IP 모양이 아니면 IP별 제한을 건너뛴다")
    void IP가_없거나_이상하면_건너뜀() throws Exception {
        send("a@test.com").andExpect(status().isNoContent());
        sendFrom("not an ip; DROP", "b@test.com").andExpect(status().isNoContent());
        sendFrom("1".repeat(46), "c@test.com").andExpect(status().isNoContent());
        // 16진수 글자로만 된 이름은 DNS로 찾지 않고 버린다
        sendFrom("bad.cafe", "d@test.com").andExpect(status().isNoContent());
        assertThat(store.ipKeyCount()).isZero();
    }
}
