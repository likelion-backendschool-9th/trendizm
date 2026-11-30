package com.trendizm.backend.member.adapter.in.web.dto;

import com.trendizm.backend.global.validation.NicknamePattern;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 내 정보 수정 요청. 바꿀 항목만 보낸다(보내지 않은 항목은 그대로).
 * 닉네임 규칙은 가입(SignupRequest)과 같다.
 */
public record UpdateProfileRequest(
        @Size(min = 2, max = 30, message = "닉네임은 2자 이상 30자 이하여야 합니다.")
        @Pattern(regexp = NicknamePattern.REGEXP, message = NicknamePattern.MESSAGE)
        String nickname,

        Boolean notificationEnabled,

        Boolean marketingAgreed
) {
}
