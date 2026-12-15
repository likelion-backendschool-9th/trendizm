package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.Member;

/**
 * 관리자 화면에 붙이는 회원 연락 정보. 닉네임과 이메일을 함께 준다.
 * getMembers가 돌려주는 MemberResponse는 이메일을 담지 않아서, 충전 목록처럼 이메일이 필요할 때만 쓴다.
 */
public record MemberContactResponse(Long id, String nickname, String email) {

    public static MemberContactResponse from(Member member) {
        return new MemberContactResponse(member.getId(), member.getNickname(), member.getEmail());
    }
}
