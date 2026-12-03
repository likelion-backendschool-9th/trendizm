package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminMemberSummary;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberAdminStats;
import com.trendizm.backend.member.application.dto.MemberSanctionHistory;
import com.trendizm.backend.member.application.dto.SanctionMemberCommand;

/** 관리자 회원 관리. 회원은 member, 활동 수는 각 도메인에서 받아 합친다 */
public interface AdminMemberService {

    /** 조건은 MemberAdminService.getMembers와 같다 */
    PageResponse<AdminMemberSummary> getMembers(String status, String keyword, int page, int size);

    MemberAdminStats getStats();

    MemberSanctionHistory getSanctions(Long memberId);

    /** 이용 제한. 실패는 MemberAdminService.sanction과 같다 */
    void sanction(SanctionMemberCommand command);

    /** 이용 제한을 일찍 풀기. 실패는 MemberAdminService.releaseSanction과 같다 */
    void releaseSanction(Long memberId, Long sanctionId, Long adminId, String releaseType);
}
