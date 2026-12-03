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
            MailProperties properties = new MailProperties(host, 587, "", "", "", "trendizm");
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
        assertThat(new MailProperties("smtp.gmail.com", 587, "team@gmail.com", "pw", "", "trendizm").fromAddress())
                .isEqualTo("team@gmail.com");
        assertThat(new MailProperties("smtp.gmail.com", 587, "team@gmail.com", "pw", "no-reply@gmail.com", "trendizm")
                .fromAddress()).isEqualTo("no-reply@gmail.com");
    }

    @Test
    @DisplayName("메일 본문에 인증번호와 유효 시간이 들어간다")
    void 본문() {
        assertThat(SmtpVerificationMailSender.body("012345")).contains("012345").contains("10분");
    }
}
