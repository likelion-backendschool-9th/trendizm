package com.trendizm.backend.auth.application.port.out.external;

/**
 * 인증 메일 발송(가입 인증번호, 비밀번호 재설정 링크). 구현체는 adapter/out/mail/SmtpVerificationMailSender.
 * 테스트에서는 보낸 번호를 기록만 하는 구현을 쓴다(src/test/.../RecordingVerificationMailSender).
 */
public interface VerificationMailSender {

    /** 보내지 못하면 RuntimeException을 던진다 */
    void sendSignupCode(String email, String code);

    /**
     * 비밀번호 재설정 링크를 보낸다. 링크 주소(사이트 주소 + /forgot-password/reset#token=)는 구현체가 설정값으로 만든다.
     * 요청의 Host 헤더로 만들지 않는다(헤더를 바꿔 보낸 요청이면 남의 주소로 토큰이 담긴 링크가 나간다).
     * 보내지 못하면 RuntimeException을 던진다
     */
    void sendPasswordResetLink(String email, String token);
}
