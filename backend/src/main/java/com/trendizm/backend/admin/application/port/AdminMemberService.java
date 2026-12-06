package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminMemberSummary;
import com.trendizm.backend.admin.application.dto.AdminReceivedAccuses;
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

    /** 회원이 받은 신고(요약과 최신순 목록 한 페이지). 탈퇴 회원도 된다. 없는 회원이면 MEMBER_NOT_FOUND */
    AdminReceivedAccuses getReceivedAccuses(Long memberId, int page, int size);

    /** 이용 제한. 실패는 MemberAdminService.sanction과 같다 */
    void sanction(SanctionMemberCommand command);

    /** 이용 제한을 일찍 풀기. 실패는 MemberAdminService.releaseSanction과 같다 */
    void releaseSanction(Long memberId, Long sanctionId, Long adminId, String releaseType);
}
