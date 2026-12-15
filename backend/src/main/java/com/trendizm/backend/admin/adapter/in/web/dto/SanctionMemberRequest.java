package com.trendizm.backend.admin.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원 이용 제한. 예: { "period": "7d", "reason": "abuse", "detail": "댓글에서 반복해서 욕설을 했습니다." }
 * period는 1d, 3d, 7d, 30d, permanent(영구). reason은 abuse, hate, sexual, spam, false_info, privacy, impersonation, copyright,
 * report_abuse, etc. detail은 제한된 회원에게도 보이고, reason이 etc면 필수다.
 */
public record SanctionMemberRequest(
        @NotBlank(message = "제한 기간을 골라 주세요.")
        String period,

        @NotBlank(message = "제한 사유를 골라 주세요.")
        String reason,

        @Size(max = 500, message = "위반 내용은 500자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "위반 내용에 쓸 수 없는 문자가 들어 있습니다.")
        String detail
) {
}
