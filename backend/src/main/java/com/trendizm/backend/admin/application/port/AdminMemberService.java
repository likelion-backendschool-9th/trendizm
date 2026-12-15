package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminMemberAccusesResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesCountsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesResponse;
import com.trendizm.backend.admin.application.dto.AdminMembersResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;

/** 관리자 회원 관리. 회원은 member, 활동 수는 각 도메인에서 받아 합친다 */
public interface AdminMemberService {

    /** 조건은 MemberAdminService.getMembers와 같다 */
    PageResponse<AdminMembersResponse> getMembers(String status, String keyword, int page, int size);

    AdminMembersStatsResponse getStats();

    AdminMemberSanctionsResponse getSanctions(Long memberId);

    /** 회원이 받은 신고(요약과 최신순 목록 한 페이지). 탈퇴 회원도 된다. 없는 회원이면 MEMBER_NOT_FOUND */
    AdminMemberAccusesResponse getReceivedAccuses(Long memberId, int page, int size);

    /**
     * 회원 한 명의 활동 수 6개. 회원 목록과 같은 getActivityCounts·getReviewCounts다.
     * 없는 회원이면 MEMBER_NOT_FOUND
     */
    AdminMemberActivitiesCountsResponse getActivityCounts(Long memberId);

    /**
     * 그 종류의 활동 한 페이지. kind는 MemberActivityKind.slug.
     * 없는 회원이면 MEMBER_NOT_FOUND, 없는 kind면 ADMIN_INVALID_ACTIVITY_KIND
     */
    PageResponse<AdminMemberActivitiesResponse> getActivities(Long memberId, String kind, int page, int size);

    /** 이용 제한. 실패는 MemberAdminService.sanction과 같다 */
    void sanction(SanctionMemberCommand command);

    /** 이용 제한을 일찍 풀기. 실패는 MemberAdminService.releaseSanction과 같다 */
    void releaseSanction(Long memberId, Long sanctionId, Long adminId, String releaseType);
}
