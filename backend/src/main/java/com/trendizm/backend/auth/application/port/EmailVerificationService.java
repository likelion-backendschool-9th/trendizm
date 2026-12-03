package com.trendizm.backend.auth.application.port;

/**
 * 회원가입 전 이메일 인증. 순서: 인증번호 받기(sendSignupCode) → 번호 확인(confirmSignupCode) → 가입(AuthService.signup).
 * 인증 상태는 Redis에만 잠깐 두고 DB에는 남기지 않는다. 확인한 이메일은 30분 안에 가입해야 한다.
 */
public interface EmailVerificationService {

    /**
     * 6자리 인증번호를 메일로 보낸다. 번호는 10분 동안 쓸 수 있고, 다시 받으면 앞의 번호는 쓸 수 없다.
     * 이미 가입한(탈퇴 후 익명화 전 포함) 이메일이면 EMAIL_ALREADY_REGISTERED(409),
     * 1분 안에 다시 요청하면 EMAIL_CODE_COOLDOWN(429), 하루 요청 수를 넘으면 EMAIL_SEND_LIMIT(429),
     * 메일 서버 오류면 EMAIL_SEND_FAILED(503)
     */
    void sendSignupCode(String email);

    /**
     * 인증번호를 확인한다. 맞으면 이 이메일로 30분 안에 가입할 수 있다.
     * 틀리면 EMAIL_CODE_MISMATCH(400, 남은 횟수 포함), 5번 틀렸거나 번호가 없거나 만료됐으면 EMAIL_CODE_EXPIRED(400)
     */
    void confirmSignupCode(String email, String code);
}
