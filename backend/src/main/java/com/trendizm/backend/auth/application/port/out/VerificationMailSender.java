package com.trendizm.backend.auth.application.port.out;

/**
 * 인증번호 메일 발송. 구현체는 adapter/out/mail/SmtpVerificationMailSender.
 * 테스트에서는 보낸 번호를 기록만 하는 구현을 쓴다(src/test/.../RecordingVerificationMailSender).
 */
public interface VerificationMailSender {

    /** 보내지 못하면 RuntimeException을 던진다 */
    void sendSignupCode(String email, String code);
}
