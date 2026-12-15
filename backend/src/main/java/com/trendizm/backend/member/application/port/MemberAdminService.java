package com.trendizm.backend.member.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.MemberAdminSummaryResponse;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;

/** 관리자용 회원 조회와 이용 제한. 관리자 API(admin 패키지)가 부른다. 탈퇴한 회원은 다루지 않는다(MEMBER_NOT_FOUND) */
public interface MemberAdminService {

    /**
     * 회원 목록을 최근 가입 순으로. status는 all(전체), active(활성), suspended(이용 제한)이고
     * 그 밖의 값이면 MEMBER_INVALID_STATUS_FILTER.
     * keyword가 닉네임이나 이메일에 들어간 회원만 준다(대소문자 무시). 비었으면(보이지 않는 문자만 있는 경우 포함) 거르지 않는다
     */
    PageResponse<MemberAdminSummaryResponse> getMembers(String status, String keyword, int page, int size);

    AdminMembersStatsResponse getStats();

    /** 회원의 제재 이력과 위반 횟수 */
    AdminMemberSanctionsResponse getSanctions(Long memberId);

    /**
     * 이용을 제한한다. 제한하면 로그인과 토큰 재발급이 막히고, 기간이 끝나면 저절로 풀린다.
     * 이미 발급된 액세스 토큰은 만료(30분)까지 쓸 수 있다.
     * 기간·사유·내용이 잘못됐으면 MEMBER_INVALID_SANCTION_PERIOD, MEMBER_INVALID_SANCTION_REASON,
     * MEMBER_SANCTION_DETAIL_REQUIRED, MEMBER_INVALID_SANCTION_DETAIL.
     * 관리자면 MEMBER_ADMIN_SUSPENSION, 이미 제한 중이면 MEMBER_ALREADY_SANCTIONED(기간을 바꾸려면 풀고 다시 제한한다)
     */
    void sanction(SanctionMemberCommand command);

    /**
     * 제한을 일찍 푼다. releaseType은 early(감경) 또는 canceled(오처분 취소)이고 그 밖의 값이면 MEMBER_INVALID_RELEASE_TYPE.
     * 그 회원의 제재가 아니면 MEMBER_SANCTION_NOT_FOUND, 이미 풀렸거나 기간이 끝났으면 MEMBER_SANCTION_ENDED
     */
    void releaseSanction(Long memberId, Long sanctionId, Long adminId, String releaseType);
}
