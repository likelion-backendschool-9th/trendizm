package com.trendizm.backend.auth.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.trendizm.backend.auth.config.MailProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SmtpVerificationMailSenderTest {

    @Test
    @DisplayName("메일 설정(host)이 비어 있으면 보내지 않고 로그만 남긴다(예외 없음)")
    void 설정_없으면_로그만() {
        for (String host : new String[] {null, "", "  "}) {
            MailProperties properties = new MailProperties(host, 587, "", "", "", "trendizm", "http://localhost:3000");
            assertThat(properties.enabled()).isFalse();
            assertThatCode(() -> new SmtpVerificationMailSender(properties).sendSignupCode("a@test.com", "123456"))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("로그에 남기는 이메일은 첫 글자와 도메인만 보인다")
    void 이메일_가리기() {
        assertThat(SmtpVerificationMailSender.mask("member@test.com")).isEqualTo("m***@test.com");
        assertThat(SmtpVerificationMailSender.mask("@test.com")).isEqualTo("***");
    }

    @Test
    @DisplayName("보내는 주소를 비워 두면 로그인 계정 주소를 쓴다")
    void 보내는_주소() {
        assertThat(new MailProperties("smtp.gmail.com", 587, "team@gmail.com", "pw", "", "trendizm", "http://localhost:3000").fromAddress())
                .isEqualTo("team@gmail.com");
        assertThat(new MailProperties("smtp.gmail.com", 587, "team@gmail.com", "pw", "no-reply@gmail.com", "trendizm", "http://localhost:3000")
                .fromAddress()).isEqualTo("no-reply@gmail.com");
    }

    @Test
    @DisplayName("메일 본문에 인증번호와 유효 시간이 들어간다")
    void 본문() {
        assertThat(SmtpVerificationMailSender.body("012345")).contains("012345").contains("10분");
    }

    @Test
    @DisplayName("재설정 링크는 설정한 사이트 주소로 만든다. 끝의 /는 떼고, 비어 있으면 로컬 프론트 주소를 쓴다")
    void 재설정_링크() {
        MailProperties prod = new MailProperties("", 587, "", "", "", "trendizm", "https://trendizm.newlecture.com/");
        assertThat(prod.passwordResetLink("abc"))
                .isEqualTo("https://trendizm.newlecture.com/forgot-password/reset#token=abc");
        MailProperties blank = new MailProperties("", 587, "", "", "", "trendizm", " ");
        assertThat(blank.passwordResetLink("abc")).isEqualTo("http://localhost:3000/forgot-password/reset#token=abc");
        assertThatCode(() -> new SmtpVerificationMailSender(prod).sendPasswordResetLink("a@test.com", "abc"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("재설정 메일 본문에 링크와 유효 시간, 요청하지 않았을 때의 안내가 들어간다")
    void 재설정_본문() {
        String body = SmtpVerificationMailSender.resetBody("https://trendizm.newlecture.com/forgot-password/reset#token=abc");
        assertThat(body).contains("/forgot-password/reset#token=abc").contains("30분").contains("무시");
    }

    @Test
    @DisplayName("메일 설정이 없을 때 재설정 링크는 로컬 주소일 때만 로그에 남긴다(운영 로그로 남의 비밀번호를 바꾸지 못하게)")
    void 로컬만_링크_로그() {
        assertThat(SmtpVerificationMailSender.isLocal("http://localhost:3000/forgot-password/reset#token=a")).isTrue();
        assertThat(SmtpVerificationMailSender.isLocal("http://127.0.0.1:3000/forgot-password/reset#token=a")).isTrue();
        assertThat(SmtpVerificationMailSender.isLocal("https://trendizm.newlecture.com/forgot-password/reset#token=a")).isFalse();
        assertThat(SmtpVerificationMailSender.isLocal("http://localhost.evil.com/forgot-password/reset#token=a")).isFalse();
    }
}
