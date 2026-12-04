package com.trendizm.backend.auth.adapter.in.web.dto;

/**
 * 이메일 인증번호 확인 응답. verificationToken은 가입 요청(SignupRequest.emailVerificationToken)에 그대로 넣는다.
 * 30분 동안 한 번 쓸 수 있고, 번호를 다시 확인하면 앞의 토큰은 쓸 수 없다
 */
public record EmailVerificationResponse(String verificationToken) {

    /** 실수로 로그에 찍혀도 토큰이 보이지 않게 한다 */
    @Override
    public String toString() {
        return "EmailVerificationResponse[verificationToken=***]";
    }
}
