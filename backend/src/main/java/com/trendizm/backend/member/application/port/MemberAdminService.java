package com.trendizm.backend.member.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberAdminStats;
import com.trendizm.backend.member.application.dto.MemberAdminSummary;

/** 관리자용 회원 조회와 이용 제한. 관리자 API(admin 패키지)가 부른다. 탈퇴한 회원은 다루지 않는다 */
public interface MemberAdminService {

    /**
     * 회원 목록을 최근 가입 순으로. status는 all(전체), active(활성), suspended(이용 제한)이고
     * 그 밖의 값이면 MEMBER_INVALID_STATUS_FILTER.
     * keyword가 닉네임이나 이메일에 들어간 회원만 준다(대소문자 무시). 비었으면(보이지 않는 문자만 있는 경우 포함) 거르지 않는다
     */
    PageResponse<MemberAdminSummary> getMembers(String status, String keyword, int page, int size);

    MemberAdminStats getStats();

    /**
     * 이용을 제한하거나(suspended = true) 제한을 푼다(false). 관리자가 풀 때까지 제한되고, 이미 그 상태면 그대로다.
     * 제한하면 로그인과 토큰 재발급이 막힌다. 이미 발급된 액세스 토큰은 만료(30분)까지 쓸 수 있다.
     * 없거나 탈퇴한 회원이면 MEMBER_NOT_FOUND, 관리자를 제한하려고 하면 MEMBER_ADMIN_SUSPENSION
     */
    void changeSuspension(Long memberId, boolean suspended);
}
