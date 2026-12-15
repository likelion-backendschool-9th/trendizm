package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.adapter.in.web.dto.ReleaseSanctionRequest;
import com.trendizm.backend.admin.adapter.in.web.dto.SanctionMemberRequest;
import com.trendizm.backend.admin.application.dto.AdminMemberAccusesResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesCountsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesResponse;
import com.trendizm.backend.admin.application.dto.AdminMembersResponse;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 회원 관리. /api/admin/**은 ADMIN만 쓸 수 있다. 회원 목록에는 탈퇴한 회원이 나오지 않는다 */
@RestController
@RequestMapping("/api/admin/members")
@RequiredArgsConstructor
public class AdminMemberController {

    private final AdminMemberService memberService;

    /**
     * 회원 목록(최근 가입 순)과 활동 수. status는 all(기본), active(활성), suspended(이용 제한).
     * q는 닉네임이나 이메일에서 찾을 글자. 예: GET /api/admin/members?status=suspended&amp;q=kim&amp;page=0&amp;size=20
     */
    @GetMapping
    public PageResponse<AdminMembersResponse> getMembers(
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(required = false)
            @Size(max = 100, message = "검색어는 100자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return memberService.getMembers(status, q, page, size);
    }

    /** 회원 수: 전체, 활성, 이용 제한 */
    @GetMapping("/stats")
    public AdminMembersStatsResponse getStats() {
        return memberService.getStats();
    }

    /**
     * 회원이 받은 신고(그 회원의 글이 신고된 것): 요약(전체·처리 대기 신고 건수, 조치된·광고 표시된 글 수)과 최신순 목록.
     * 예: GET /api/admin/members/3/accuses?page=0&amp;size=10
     */
    @GetMapping("/{memberId}/accuses")
    public AdminMemberAccusesResponse getReceivedAccuses(
            @PathVariable Long memberId,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return memberService.getReceivedAccuses(memberId, page, size);
    }

    /**
     * 회원 한 명의 활동 수. 회원 목록의 작성 글·댓글·평점과 같은 기준이다.
     * 예: GET /api/admin/members/3/activities/counts
     */
    @GetMapping("/{memberId}/activities/counts")
    public AdminMemberActivitiesCountsResponse getActivityCounts(@PathVariable Long memberId) {
        return memberService.getActivityCounts(memberId);
    }

    /**
     * 그 종류의 활동 한 페이지. kind는 meme-opinion, meme-comment, item-question, item-recommendation,
     * item-comment, rating-review. 예: GET /api/admin/members/3/activities?kind=meme-opinion&page=0&size=10
     */
    @GetMapping("/{memberId}/activities")
    public PageResponse<AdminMemberActivitiesResponse> getActivities(
            @PathVariable Long memberId,
            @RequestParam String kind,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 50, message = "size는 50 이하여야 합니다.") int size) {
        return memberService.getActivities(memberId, kind, page, size);
    }

    /** 회원의 제재 이력(최근 것부터)과 위반 횟수 */
    @GetMapping("/{memberId}/sanctions")
    public AdminMemberSanctionsResponse getSanctions(@PathVariable Long memberId) {
        return memberService.getSanctions(memberId);
    }

    /** 이용 제한. 기간이 끝나면 저절로 풀린다. 예: POST /api/admin/members/3/sanctions { "period": "7d", "reason": "abuse" } */
    @PostMapping("/{memberId}/sanctions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sanction(@PathVariable Long memberId, @Valid @RequestBody SanctionMemberRequest request,
                         @AuthenticationPrincipal(expression = "id") Long adminId) {
        memberService.sanction(new SanctionMemberCommand(
                memberId, adminId, request.period(), request.reason(), request.detail()));
    }

    /** 이용 제한을 일찍 풀기. 예: POST /api/admin/members/3/sanctions/12/release { "type": "early" } */
    @PostMapping("/{memberId}/sanctions/{sanctionId}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void releaseSanction(@PathVariable Long memberId, @PathVariable Long sanctionId,
                                @Valid @RequestBody ReleaseSanctionRequest request,
                                @AuthenticationPrincipal(expression = "id") Long adminId) {
        memberService.releaseSanction(memberId, sanctionId, adminId, request.type());
    }
}
