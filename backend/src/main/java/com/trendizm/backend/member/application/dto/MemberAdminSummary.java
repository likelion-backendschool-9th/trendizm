package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.Member;
import java.time.LocalDateTime;

/**
 * 관리자 회원 관리의 회원 하나. 이메일이 들어 있으므로 관리자 API에서만 쓴다. admin은 관리자 계정인지(이용을 제한할 수 없다).
 * sanctionId는 지금 걸려 있는 제재의 id(제한을 풀 때 쓴다). 제한 중이 아니면 null
 */
public record MemberAdminSummary(Long id, String nickname, String email, boolean admin, Long sanctionId,
                                 LocalDateTime createdAt) {

    public static MemberAdminSummary from(Member member, Long sanctionId) {
        return new MemberAdminSummary(member.getId(), member.getNickname(), member.getEmail(), member.isAdmin(),
                sanctionId, member.getCreatedAt());
    }
}
