package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;

/**
 * 로그인 확인용 회원 정보. 암호화된 비밀번호가 들어 있으므로 auth(로그인)에서만 쓴다.
 * 응답이나 로그에 그대로 내보내지 않는다.
 * restoreDeadline은 탈퇴한 회원이 복구할 수 있는 마지막 시각(탈퇴하지 않았으면 null).
 */
public record MemberCredentials(Long id, String encodedPassword, String role, boolean withdrawn, boolean suspended,
                                Instant restoreDeadline) {

    public static MemberCredentials from(Member member) {
        return new MemberCredentials(
                member.getId(), member.getPassword(), member.getRole().name(),
                member.isWithdrawn(), member.isSuspended(), member.getRestoreDeadline());
    }

    /** 실수로 로그에 찍혀도 비밀번호가 보이지 않게 한다 */
    @Override
    public String toString() {
        return "MemberCredentials[id=" + id + ", role=" + role + ", withdrawn=" + withdrawn
                + ", suspended=" + suspended + "]";
    }
}
