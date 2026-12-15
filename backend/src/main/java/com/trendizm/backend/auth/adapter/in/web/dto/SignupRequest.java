package com.trendizm.backend.auth.adapter.in.web.dto;

import com.trendizm.backend.global.validation.BcryptPassword;
import com.trendizm.backend.global.validation.NicknamePattern;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청. 비밀번호 확인 칸은 프론트에서만 비교한다.
 * 비밀번호는 64자 이하이면서 UTF-8 72바이트 이하(@BcryptPassword). BCrypt는 72바이트를 넘으면 암호화하지 못한다.
 */
public record SignupRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 아닙니다.")
        @Size(max = 100, message = "이메일은 100자 이하여야 합니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하여야 합니다.")
        @BcryptPassword
        String password,

        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Size(min = 2, max = 30, message = "닉네임은 2자 이상 30자 이하여야 합니다.")
        @Pattern(regexp = NicknamePattern.REGEXP, message = NicknamePattern.MESSAGE)
        String nickname,

        @AssertTrue(message = "이용약관에 동의해 주세요.")
        boolean agreeTerms,

        @AssertTrue(message = "개인정보 처리방침에 동의해 주세요.")
        boolean agreePrivacy,

        boolean marketingAgreed,

        /** 이메일 인증 번호를 확인할 때 받은 가입 토큰. 없거나 틀리면 서비스가 EMAIL_NOT_VERIFIED로 거절한다 */
        @Size(max = 100, message = "이메일 인증 정보가 올바르지 않습니다.")
        String emailVerificationToken
) {

    /** 실수로 로그에 찍혀도 비밀번호와 가입 토큰이 보이지 않게 한다 (LoginRequest와 같음) */
    @Override
    public String toString() {
        return "SignupRequest[email=" + email + ", password=***, nickname=" + nickname
                + ", agreeTerms=" + agreeTerms + ", agreePrivacy=" + agreePrivacy
                + ", marketingAgreed=" + marketingAgreed + ", emailVerificationToken=***]";
    }
}
