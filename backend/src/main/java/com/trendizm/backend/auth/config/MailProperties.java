package com.trendizm.backend.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 회원가입 인증 메일을 보낼 SMTP 설정 (trendizm.mail.*). host가 비어 있으면 메일을 보내지 않고 인증번호를 로그에만 남긴다(로컬·테스트).
 * 운영은 서버 .env의 값을 compose.prod.yaml이 TRENDIZM_MAIL_* 환경 변수로 넘긴다.
 * <pre>
 * trendizm:
 *   mail:
 *     host: smtp.gmail.com     # 비우면 메일을 보내지 않는다
 *     port: 587                # STARTTLS
 *     username: ${MAIL_USERNAME}
 *     password: ${MAIL_PASSWORD}   # Gmail은 앱 비밀번호. 커밋하지 않는다
 *     from: ${MAIL_USERNAME}   # 보내는 주소. 비우면 username
 *     site-url: https://trendizm.newlecture.com  # 비밀번호 재설정 링크의 사이트 주소. 기본값은 로컬 프론트(http://localhost:3000)
 * </pre>
 * Spring Boot의 spring.mail.* 대신 따로 두는 이유: STARTTLS·타임아웃 같은 세부 설정(spring.mail.properties.*)은
 * 키에 점이 들어가 환경 변수로 넘기기 어렵다. 여기 값만 넘기면 나머지는 SmtpVerificationMailSender가 정한다.
 */
@ConfigurationProperties("trendizm.mail")
public record MailProperties(
        String host,
        @DefaultValue("587") int port,
        String username,
        String password,
        String from,
        @DefaultValue("trendizm") String fromName,
        @DefaultValue("http://localhost:3000") String siteUrl
) {

    /**
     * 비밀번호 재설정 링크. 사이트 주소 끝의 /는 떼고 붙인다.
     * 토큰은 쿼리(?token=)가 아니라 주소의 # 뒤에 둔다. # 뒷부분은 브라우저가 서버로 보내지 않아서
     * nginx 접근 로그나 Referer에 토큰이 남지 않는다. 화면(forgot-password/reset)이 브라우저에서 읽는다
     */
    public String passwordResetLink(String token) {
        String base = siteUrl == null || siteUrl.isBlank() ? "http://localhost:3000" : siteUrl.strip().replaceAll("/+$", "");
        return base + "/forgot-password/reset#token=" + token;
    }

    public boolean enabled() {
        return host != null && !host.isBlank();
    }

    /** 보내는 주소. from이 비어 있으면 로그인 계정(username)을 쓴다 */
    public String fromAddress() {
        return from == null || from.isBlank() ? username : from;
    }

    /** 실수로 로그에 찍혀도 비밀번호가 보이지 않게 한다 */
    @Override
    public String toString() {
        return "MailProperties[host=" + host + ", port=" + port + ", username=" + username + ", from=" + from
                + ", siteUrl=" + siteUrl + "]";
    }
}
