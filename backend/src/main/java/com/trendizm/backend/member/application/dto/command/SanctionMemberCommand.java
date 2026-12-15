package com.trendizm.backend.member.application.dto.command;

/**
 * 회원 이용 제한. period는 1d·3d·7d·30d·permanent, reason은 SanctionReason의 slug(예: "false_info"),
 * detail은 제한된 회원에게도 보이는 위반 내용(reason이 etc면 필수), adminId는 제한하는 관리자
 */
public record SanctionMemberCommand(Long memberId, Long adminId, String period, String reason, String detail) {
}
