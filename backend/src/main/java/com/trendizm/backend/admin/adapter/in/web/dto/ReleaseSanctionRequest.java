package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** 이용 제한 풀기. 예: { "type": "early" } 감경(위반 횟수에 넣음), { "type": "canceled" } 오처분 취소(횟수에서 뺌) */
public record ReleaseSanctionRequest(
        @NotBlank(message = "제한을 푸는 이유를 골라 주세요.")
        String type
) {
}
