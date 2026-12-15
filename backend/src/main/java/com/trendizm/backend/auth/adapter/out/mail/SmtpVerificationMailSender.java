package com.trendizm.backend.auth.adapter.out.mail;

import com.trendizm.backend.auth.application.port.out.external.VerificationMailSender;
import com.trendizm.backend.auth.config.MailProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.util.Properties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * 인증 메일(가입 인증번호, 비밀번호 재설정 링크)을 SMTP로 보낸다. 메일 설정(trendizm.mail.host)이 비어 있으면 보내지 않고
 * 로그에 번호·링크를 남긴다.
 * 로컬에서 메일 계정 없이 가입을 시험하려는 용도다. 운영에 설정이 없으면 서버를 켤 때 경고를 남긴다.
 * - 발송기는 Spring Boot 자동 설정(spring.mail.*) 대신 여기서 만든다. compose는 값이 없을 때도 빈 문자열로 넘기는데,
 *   빈 host로 발송기가 만들어지면 보낼 때마다 실패하기 때문이다. host가 비어 있지 않을 때만 만든다.
 * - STARTTLS를 반드시 쓴다(암호화하지 않은 연결로는 보내지 않는다).
 * - 연결·응답 시간을 10초로 제한한다. 메일 서버가 응답하지 않을 때 요청 스레드가 무한정 묶이지 않게 한다.
 */
@Slf4j
@Component
public class SmtpVerificationMailSender implements VerificationMailSender {

    static final String SUBJECT = "[trendizm] 회원가입 인증번호";
    static final String RESET_SUBJECT = "[trendizm] 비밀번호 재설정 안내";
    private static final String TIMEOUT_MILLIS = "10000";

    private final JavaMailSender javaMailSender;
    private final MailProperties properties;

    public SmtpVerificationMailSender(MailProperties properties) {
        this.javaMailSender = properties.enabled() ? createSender(properties) : null;
        this.properties = properties;
        if (this.javaMailSender == null) {
            log.warn("메일 설정(trendizm.mail.host)이 없어 인증번호를 메일 대신 로그로 남깁니다. 운영이면 설정을 확인하세요.");
        }
    }

    @Override
    public void sendSignupCode(String email, String code) {
        if (javaMailSender == null) {
            // 이메일은 가려서 남긴다. 운영에서 설정이 빠졌을 때도 로그에 주소가 그대로 쌓이지 않게 한다
            log.info("[메일 설정 없음] 회원가입 인증번호 email={} code={}", mask(email), code);
            return;
        }
        send(email, SUBJECT, body(code));
    }

    @Override
    public void sendPasswordResetLink(String email, String token) {
        String link = properties.passwordResetLink(token);
        if (javaMailSender == null) {
            // 링크는 로컬 주소일 때만 남긴다. 운영에서 메일 설정이 빠졌을 때 로그를 볼 수 있는 사람이 남의 비밀번호를 바꾸지 못하게 한다
            if (isLocal(link)) {
                log.info("[메일 설정 없음] 비밀번호 재설정 링크 email={} link={}", mask(email), link);
            } else {
                log.warn("[메일 설정 없음] 비밀번호 재설정 메일을 보내지 못함 email={} (링크는 남기지 않음)", mask(email));
            }
            return;
        }
        send(email, RESET_SUBJECT, resetBody(link));
    }

    private void send(String email, String subject, String text) {
        MimeMessage message = javaMailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(properties.fromAddress(), properties.fromName());
            helper.setTo(email);
            helper.setSubject(subject);
            helper.setText(text, false);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new MailSendException("인증 메일을 만들지 못했습니다.", e);
        }
        javaMailSender.send(message);
    }

    static boolean isLocal(String link) {
        return link.startsWith("http://localhost:") || link.startsWith("http://localhost/")
                || link.startsWith("http://127.0.0.1:") || link.startsWith("http://127.0.0.1/");
    }

    /** a***@test.com처럼 첫 글자와 도메인만 남긴다 */
    static String mask(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    private static JavaMailSender createSender(MailProperties properties) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(properties.host());
        sender.setPort(properties.port());
        sender.setUsername(properties.username());
        sender.setPassword(properties.password());
        sender.setDefaultEncoding("UTF-8");
        Properties javaMail = sender.getJavaMailProperties();
        javaMail.put("mail.transport.protocol", "smtp");
        javaMail.put("mail.smtp.auth", "true");
        javaMail.put("mail.smtp.starttls.enable", "true");
        javaMail.put("mail.smtp.starttls.required", "true");
        javaMail.put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);
        javaMail.put("mail.smtp.timeout", TIMEOUT_MILLIS);
        javaMail.put("mail.smtp.writetimeout", TIMEOUT_MILLIS);
        return sender;
    }

    static String body(String code) {
        return """
                trendizm 회원가입 인증번호입니다.

                인증번호: %s

                10분 안에 가입 화면에 입력해 주세요.
                본인이 요청하지 않았다면 이 메일은 무시하셔도 됩니다.
                """.formatted(code);
    }

    static String resetBody(String link) {
        return """
                trendizm 비밀번호 재설정 안내입니다.

                아래 링크에서 새 비밀번호를 설정해 주세요.
                %s

                링크는 30분 동안 한 번만 쓸 수 있어요.
                본인이 요청하지 않았다면 이 메일은 무시하셔도 됩니다. 비밀번호는 바뀌지 않아요.
                """.formatted(link);
    }
}
