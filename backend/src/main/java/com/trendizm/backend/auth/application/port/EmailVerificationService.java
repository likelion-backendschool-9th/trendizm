package com.trendizm.backend.auth.application.port;

import com.trendizm.backend.auth.application.dto.AuthEmailVerificationConfirmResponse;

/**
 * 회원가입 전 이메일 인증. 순서: 인증번호 받기(sendSignupCode) → 번호 확인(confirmSignupCode) → 가입(AuthService.signup).
 * 인증 상태는 Redis에만 잠깐 두고 DB에는 남기지 않는다. 확인한 이메일은 30분 안에 가입해야 한다.
 * 번호를 확인하면 가입 토큰을 준다. 가입할 때 이 토큰을 함께 보내야 해서, 이메일 주소만 아는 다른 사람은
 * 그 30분 사이에 그 이메일로 먼저 가입할 수 없다.
 */
public interface EmailVerificationService {

    /**
     * 6자리 인증번호를 메일로 보낸다. 번호는 10분 동안 쓸 수 있고, 다시 받으면 앞의 번호는 쓸 수 없다.
     * 이미 가입한(탈퇴 후 익명화 전 포함) 이메일이면 EMAIL_ALREADY_REGISTERED(409),
     * 1분 안에 다시 요청하면 EMAIL_CODE_COOLDOWN(429), 하루 요청 수를 넘으면 EMAIL_SEND_LIMIT(429),
     * 같은 IP에서 하루에 요청할 수 있는 메일 수(비밀번호 찾기와 합쳐 센다)를 넘으면 MAIL_IP_LIMIT(429),
     * 메일 서버 오류면 EMAIL_SEND_FAILED(503).
     * clientIp는 요청한 사람의 IP(proxy가 넘긴 X-Real-IP)다. 없으면 IP별 제한을 건너뛴다(로컬 실행·테스트)
     */
    void sendSignupCode(String email, String clientIp);

    /**
     * 인증번호를 확인한다. 맞으면 가입 토큰을 돌려준다. 이 토큰과 함께 30분 안에 이 이메일로 가입할 수 있다.
     * 틀리면 EMAIL_CODE_MISMATCH(400, 남은 횟수 포함), 5번 틀렸거나 번호가 없거나 만료됐으면 EMAIL_CODE_EXPIRED(400)
     */
    AuthEmailVerificationConfirmResponse confirmSignupCode(String email, String code);
}
