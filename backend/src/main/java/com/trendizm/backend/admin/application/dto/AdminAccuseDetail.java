package com.trendizm.backend.admin.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 신고 내역에서 펼쳐 보는 신고 한 건. reason은 사유 slug(예: "hate")다.
 * reporterNickname은 신고한 회원의 닉네임이고, 탈퇴했거나 찾을 수 없으면 "탈퇴한 회원"이다.
 * 처리된 신고면 closedAt과 closeAction(slug)이 있다.
 */
public record AdminAccuseDetail(
        Long id,
        String reason,
        String description,
        Long reporterId,
        String reporterNickname,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        String closeAction
) {
}
