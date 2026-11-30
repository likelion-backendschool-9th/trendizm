package com.trendizm.backend.auth.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** 회원 탈퇴 요청. 자리를 비운 사이 다른 사람이 누르는 것을 막으려고 비밀번호를 다시 받는다 */
public record WithdrawRequest(
        @NotBlank(message = "비밀번호를 입력해 주세요.")
        String password
) {

    /** 실수로 로그에 찍혀도 비밀번호가 보이지 않게 한다 */
    @Override
    public String toString() {
        return "WithdrawRequest[password=***]";
    }
}
