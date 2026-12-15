package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;

/**
 * 다른 도메인에 넘기는 회원 정보. 비밀번호·이메일은 담지 않는다.
 * 예: 댓글 목록에 작성자 닉네임을 보여 줄 때, withdrawn이면 "탈퇴한 회원"으로 표시한다.
 * 이용이 제한된 회원인지는 담지 않는다. 로그인을 막을 때는 MemberService.findSuspension을 부른다.
 * role은 "USER", "ADMIN" 문자열이다. 다른 도메인이 member.domain.enums.Role을 import하지 않게 enum 대신 문자열로 넘긴다.
 * credentialsChangedAt은 비밀번호를 바꾼 시각(없으면 null). auth가 재발급할 때 이보다 먼저 로그인한 기기를 막는 데 쓴다.
 */
public record MemberResponse(Long id, String nickname, String role, boolean withdrawn,
                             Instant credentialsChangedAt) {

    public static MemberResponse from(Member member) {
        return new MemberResponse(member.getId(), member.getNickname(), member.getRole().name(),
                member.isWithdrawn(), member.getCredentialsChangedAt());
    }
}
