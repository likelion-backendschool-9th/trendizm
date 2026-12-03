package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminMemberSummary;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberAdminStats;

/** 관리자 회원 관리. 회원은 member, 활동 수는 각 도메인에서 받아 합친다 */
public interface AdminMemberService {

    /** 조건은 MemberAdminService.getMembers와 같다 */
    PageResponse<AdminMemberSummary> getMembers(String status, String keyword, int page, int size);

    MemberAdminStats getStats();

    /** 이용 제한(true)·해제(false). 실패는 MemberAdminService.changeSuspension과 같다 */
    void changeSuspension(Long memberId, boolean suspended);
}
