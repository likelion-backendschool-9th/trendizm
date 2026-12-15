package com.trendizm.backend.auth.adapter.in.web.dto;

import com.trendizm.backend.global.validation.BcryptPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호 찾기: 메일 링크의 토큰으로 새 비밀번호 저장. 새 비밀번호 확인 칸은 프론트에서만 비교한다.
 * 새 비밀번호 규칙은 가입(SignupRequest)과 같다.
 */
public record PasswordResetConfirmRequest(
        @NotBlank(message = "링크가 올바르지 않아요. 메일의 링크를 다시 열어 주세요.")
        @Size(max = 100, message = "링크가 올바르지 않아요. 메일의 링크를 다시 열어 주세요.")
        String token,

        @NotBlank(message = "새 비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하여야 합니다.")
        @BcryptPassword
        String newPassword
) {

    /** 실수로 로그에 찍혀도 토큰·비밀번호가 보이지 않게 한다 */
    @Override
    public String toString() {
        return "PasswordResetConfirmRequest[token=***, newPassword=***]";
    }
}
