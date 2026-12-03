package com.trendizm.backend.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.support.InMemoryEmailVerificationStore;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private InMemoryEmailVerificationStore verificationStore;

    /** 이미 가입한 회원 1명, 탈퇴한 회원 1명. @Transactional이라 테스트가 끝나면 롤백된다 */
    @BeforeEach
    void setUp() {
        verificationStore.clear();
        memberRepository.save(Member.create("member@test.com", "encoded-password", "테스트회원", false));
        Member withdrawn = Member.create("withdrawn@test.com", "encoded-password", "탈퇴회원", false);
        withdrawn.withdraw();
        memberRepository.save(withdrawn);
    }

    /** 이메일 인증을 마친 상태로 가입한다. 인증 자체는 EmailVerificationTest가 확인한다 */
    private ResultActions signup(String email, String password, String nickname, boolean agreeTerms)
            throws Exception {
        String token = verificationStore.verify(email.strip().toLowerCase(Locale.ROOT));
        return signupWithToken(email, password, nickname, agreeTerms, token);
    }

    private ResultActions signupWithToken(String email, String password, String nickname, boolean agreeTerms,
            String token) throws Exception {
        String body = """
                {"email": "%s", "password": "%s", "nickname": "%s",
                 "agreeTerms": %s, "agreePrivacy": true, "marketingAgreed": true, "emailVerificationToken": %s}
                """.formatted(email, password, nickname, agreeTerms, token == null ? "null" : "\"" + token + "\"");
        return mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    @DisplayName("회원가입에 성공하면 201이고, 이메일은 소문자로·비밀번호는 암호화해서 저장한다")
    void 회원가입_성공() throws Exception {
        signup("New@Test.com", "password123", "새회원", true)
                .andExpect(status().isCreated());

        Member saved = memberRepository.findByEmail("new@test.com").orElseThrow();
        assertThat(saved.getNickname()).isEqualTo("새회원");
        assertThat(saved.isMarketingAgreed()).isTrue();
        assertThat(saved.getPassword()).isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", saved.getPassword())).isTrue();
    }

    @Test
    @DisplayName("이메일 인증을 하지 않으면 400 EMAIL_NOT_VERIFIED이고 회원이 생기지 않는다")
    void 이메일_인증_없이_가입() throws Exception {
        signupWithToken("new@test.com", "password123", "새회원", true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        assertThat(memberRepository.findByEmail("new@test.com")).isEmpty();
    }

    @Test
    @DisplayName("인증한 사람의 토큰이 없으면, 인증된 이메일이어도 다른 사람은 그 이메일로 가입할 수 없다")
    void 다른_사람의_인증으로_가입() throws Exception {
        verificationStore.verify("new@test.com");

        signupWithToken("new@test.com", "password123", "가로채기", true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        signupWithToken("new@test.com", "password123", "가로채기", true, "guessed-token")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        assertThat(memberRepository.findByEmail("new@test.com")).isEmpty();
        assertThat(verificationStore.isVerified("new@test.com")).isTrue();
    }

    @Test
    @DisplayName("가입하면 인증 표시가 지워져 같은 인증으로 다시 가입할 수 없고, 가입이 실패하면 인증이 남는다")
    void 인증은_가입에_한_번만_쓴다() throws Exception {
        String token = verificationStore.verify("new@test.com");
        signupWithToken("new@test.com", "password123", "테스트회원", true, token)
                .andExpect(status().isConflict());
        assertThat(verificationStore.isVerified("new@test.com")).isTrue();

        signupWithToken("new@test.com", "password123", "새회원", true, token)
                .andExpect(status().isCreated());
        assertThat(verificationStore.isVerified("new@test.com")).isFalse();
    }

    @Test
    @DisplayName("비밀번호가 UTF-8 72바이트를 넘으면 500이 아니라 400 INVALID_INPUT (한글 25자 = 75바이트)")
    void 비밀번호_바이트_한도() throws Exception {
        signup("long@test.com", "가".repeat(25), "긴비번회원", true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[?(@.field == 'password')]").exists());
        signup("long@test.com", "가".repeat(24), "긴비번회원", true)
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("전각 공백·한글 채움 문자만으로 된 닉네임은 400 INVALID_INPUT (빈 닉네임으로 저장되지 않게)")
    void 보이지_않는_닉네임() throws Exception {
        for (String nickname : new String[] {"\\u3000\\u3000", "\\u3164\\u3164"}) {
            signup("blank@test.com", "password123", nickname, true)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[?(@.field == 'nickname')]").exists());
        }
        assertThat(memberRepository.findByEmail("blank@test.com")).isEmpty();
    }

    @Test
    @DisplayName("형식이 틀리면 400 INVALID_INPUT과 틀린 필드를 모두 알려 준다")
    void 형식_오류() throws Exception {
        signup("not-email", "short", "공 백", true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'password')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'nickname')]").exists());
    }

    @Test
    @DisplayName("필수 약관에 동의하지 않으면 400")
    void 필수_약관_미동의() throws Exception {
        signup("new@test.com", "password123", "새회원", false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("agreeTerms"));
    }

    @Test
    @DisplayName("이미 있는 이메일이면 대소문자가 달라도 409 DUPLICATE_EMAIL")
    void 이메일_중복() throws Exception {
        signup("MEMBER@Test.com", "password123", "새회원", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    @DisplayName("탈퇴 후 익명화 전인 이메일도 409 DUPLICATE_EMAIL")
    void 탈퇴_이메일_중복() throws Exception {
        signup("withdrawn@test.com", "password123", "새회원", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    @DisplayName("이미 있는 닉네임이면 409 DUPLICATE_NICKNAME")
    void 닉네임_중복() throws Exception {
        signup("new@test.com", "password123", "테스트회원", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_NICKNAME"));
    }

    @Test
    @DisplayName("이메일 중복 확인: 없으면 true, 있으면(대소문자 무시) false")
    void 이메일_중복_확인() throws Exception {
        mockMvc.perform(get("/api/auth/check-email").param("email", "new@test.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        mockMvc.perform(get("/api/auth/check-email").param("email", "Member@Test.com"))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    @DisplayName("이메일 중복 확인에 이메일 형식이 아니면 400")
    void 이메일_중복_확인_형식_오류() throws Exception {
        mockMvc.perform(get("/api/auth/check-email").param("email", "not-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value("email"));
    }

    @Test
    @DisplayName("닉네임 중복 확인: 없으면 true, 있으면 false")
    void 닉네임_중복_확인() throws Exception {
        mockMvc.perform(get("/api/auth/check-nickname").param("nickname", "새회원"))
                .andExpect(jsonPath("$.available").value(true));
        mockMvc.perform(get("/api/auth/check-nickname").param("nickname", "테스트회원"))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    @DisplayName("JSON이 아닌 형식으로 가입 요청하면 415 (로그인 없이도 보안 필터를 통과해 같은 형식으로 응답)")
    void 지원하지_않는_형식() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("email=a@test.com"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }
}
