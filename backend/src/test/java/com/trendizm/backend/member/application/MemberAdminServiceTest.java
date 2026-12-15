package com.trendizm.backend.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.MemberAdminSummaryResponse;
import com.trendizm.backend.member.application.dto.MemberSuspensionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 회원 목록·회원 수와 이용 제한 */
@SpringBootTest
@Transactional
class MemberAdminServiceTest {

    @Autowired private MemberAdminService memberAdminService;
    @Autowired private MemberService memberService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;

    private Long kim;
    private Long lee;
    private Long admin;
    private Long withdrawn;
    private AdminMembersStatsResponse before;

    /** 활성(김밈), 이용 제한(Lee_100%), 관리자, 탈퇴 회원을 이 순서로 만든다 */
    @BeforeEach
    void setUp() {
        before = memberAdminService.getStats();
        kim = register("Kim.Meme@test.com", "김밈");
        lee = register("lee@example.org", "Lee_100%");
        admin = register("boss@test.com", "운영자");
        withdrawn = register("gone@test.com", "떠난김밈");
        memberService.withdraw(withdrawn, "encoded", Instant.now());
        entityManager.flush();
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin);
        entityManager.clear();
        sanction(lee, "7d", "abuse", null);
    }

    private void sanction(Long memberId, String period, String reason, String detail) {
        memberAdminService.sanction(new SanctionMemberCommand(memberId, admin, period, reason, detail));
    }

    private AdminMemberSanctionsResponse.Entry latest(Long memberId) {
        return memberAdminService.getSanctions(memberId).sanctions().getFirst();
    }

    private void release(Long memberId, String type) {
        memberAdminService.releaseSanction(memberId, latest(memberId).id(), admin, type);
    }

    private Long register(String email, String nickname) {
        return memberService.register(new RegisterMemberCommand(email, "encoded", nickname, false));
    }

    private List<Long> ids(String status, String keyword) {
        return members(status, keyword).stream().map(MemberAdminSummaryResponse::id).toList();
    }

    /** 커밋하는 다른 테스트가 남긴 회원이 있어도 되도록, 여기서 만든 회원만 본다 */
    private List<MemberAdminSummaryResponse> members(String status, String keyword) {
        return memberAdminService.getMembers(status, keyword, 0, 100).content().stream()
                .filter(member -> List.of(kim, lee, admin, withdrawn).contains(member.id()))
                .toList();
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("전체는 최근 가입 순이고 탈퇴한 회원은 나오지 않는다")
    void 전체_목록() {
        List<MemberAdminSummaryResponse> members = members("all", null);

        assertThat(members).extracting(MemberAdminSummaryResponse::id).containsExactly(admin, lee, kim);
        assertThat(members).extracting(MemberAdminSummaryResponse::admin).containsExactly(true, false, false);
        assertThat(members).extracting(member -> member.sanctionId() != null).containsExactly(false, true, false);
        assertThat(members.get(2).email()).isEqualTo("kim.meme@test.com");
        assertThat(members.get(2).createdAt()).isNotNull();
    }

    @Test
    @DisplayName("상태 필터: 활성·이용 제한. 없거나 정해진 값이 아니면 MEMBER_INVALID_STATUS_FILTER")
    void 상태_필터() {
        assertThat(ids(" Active ", null)).containsExactly(admin, kim);
        assertThat(ids("suspended", null)).containsExactly(lee);
        for (String status : new String[] {null, "", "withdrawn"}) {
            assertError(() -> memberAdminService.getMembers(status, null, 0, 20), MemberErrorCode.MEMBER_INVALID_STATUS_FILTER);
        }
    }

    @Test
    @DisplayName("검색: 닉네임이나 이메일 일부로 대소문자 없이 찾고, 탈퇴 회원은 나오지 않는다. 상태 필터와 함께 쓸 수 있다")
    void 검색() {
        assertThat(ids("all", "김밈")).containsExactly(kim);
        assertThat(ids("all", "LEE_")).containsExactly(lee);
        assertThat(ids("all", "Meme@TEST")).containsExactly(kim);
        assertThat(ids("active", "lee")).isEmpty();
        assertThat(ids("all", "test.com")).containsExactly(admin, kim);
    }

    @Test
    @DisplayName("검색: %·_는 글자 그대로 찾고, 앞뒤나 중간에 섞인 보이지 않는 문자는 지운다. 그런 문자만 있으면 거르지 않는다")
    void 특수_검색어() {
        assertThat(ids("all", "100%")).containsExactly(lee);
        assertThat(ids("all", "%")).containsExactly(lee);
        assertThat(ids("all", "_")).containsExactly(lee);
        assertThat(ids("all", "\\")).isEmpty();
        assertThat(ids("all", " kim.​meme@test.com﻿")).containsExactly(kim);
        assertThat(ids("all", " ​ ")).hasSize(3);
    }

    @Test
    @DisplayName("검색: 소문자로 바꾸면 길이가 달라지는 글자(İ)가 든 닉네임도 찾는다")
    void 특이한_대소문자() {
        Long istanbul = register("ist@test.com", "İstanbul");

        assertThat(memberAdminService.getMembers("all", "İstan", 0, 20).content())
                .extracting(MemberAdminSummaryResponse::id).containsExactly(istanbul);
    }

    @Test
    @DisplayName("회원 수: 탈퇴한 회원은 세지 않는다")
    void 회원_수() {
        assertThat(memberAdminService.getStats()).isEqualTo(
                new AdminMembersStatsResponse(before.total() + 3, before.active() + 2, before.suspended() + 1));
    }

    @Test
    @DisplayName("이용 제한: 기간·사유·내용을 저장하고 바로 제한된다. 끝나는 시각은 초를 버린다")
    void 이용_제한() {
        sanction(kim, " 3D ", "False_Info", " 틀린 출처를 반복해서 올렸습니다. ");

        AdminMemberSanctionsResponse.Entry entry = latest(kim);
        assertThat(entry.reason()).isEqualTo("false_info");
        assertThat(entry.reasonLabel()).isEqualTo("허위 정보 유포");
        assertThat(entry.detail()).isEqualTo("틀린 출처를 반복해서 올렸습니다.");
        assertThat(entry.active()).isTrue();
        assertThat(entry.endsAt()).isEqualTo(entry.startedAt().plusDays(3).truncatedTo(ChronoUnit.MINUTES));
        assertThat(memberService.findSuspension(kim)).contains(
                new MemberSuspensionResponse(entry.endsAt(), "허위 정보 유포", "틀린 출처를 반복해서 올렸습니다."));
        assertThat(memberService.isNotificationEnabled(kim)).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT admin_id FROM member_sanctions WHERE id = ?", Long.class, entry.id()))
                .isEqualTo(admin);
    }

    @Test
    @DisplayName("영구 제한은 끝나는 시각이 없다. 기타가 아니면 내용은 없어도 되고, 보이지 않는 문자만 있으면 없는 것으로 본다")
    void 영구_제한() {
        sanction(kim, "permanent", "spam", " \u200B ");

        assertThat(memberService.findSuspension(kim)).contains(new MemberSuspensionResponse(null, "광고·도배", null));
    }

    @Test
    @DisplayName("기간이 끝나면 저절로 풀려 활성 회원이 되고, 이력과 위반 횟수에는 남는다. 다시 제한할 수 있다")
    void 기간_끝() {
        jdbcTemplate.update("UPDATE member_sanctions SET ends_at = ? WHERE user_id = ?", LocalDateTime.now().minusSeconds(1), lee);
        entityManager.clear();

        assertThat(memberService.findSuspension(lee)).isEmpty();
        assertThat(ids("active", null)).containsExactly(admin, lee, kim);
        assertThat(ids("suspended", null)).isEmpty();
        assertThat(memberAdminService.getStats().suspended()).isEqualTo(before.suspended());
        assertThat(latest(lee).active()).isFalse();
        assertThat(latest(lee).releaseType()).isNull();
        assertError(() -> release(lee, "early"), MemberErrorCode.MEMBER_SANCTION_ENDED);

        sanction(lee, "1d", "hate", null);
        AdminMemberSanctionsResponse history = memberAdminService.getSanctions(lee);
        assertThat(history.violationCount()).isEqualTo(2);
        assertThat(history.sanctions()).extracting(AdminMemberSanctionsResponse.Entry::reason).containsExactly("hate", "abuse");
    }

    /** 사유 slug의 최근 1년 횟수와 권장 기간 */
    private AdminMemberSanctionsResponse.ReasonCount reason(Long memberId, String slug) {
        return memberAdminService.getSanctions(memberId).reasons().stream()
                .filter(reason -> reason.reason().equals(slug)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("사유별 최근 1년 횟수와 권장 기간: 모든 사유가 오고, 같은 사유가 쌓이면 다음 단계를 권장한다. 중대 사유는 7일부터")
    void 사유별_횟수와_권장_기간() {
        List<AdminMemberSanctionsResponse.ReasonCount> reasons = memberAdminService.getSanctions(lee).reasons();

        assertThat(reasons).hasSize(10);
        assertThat(reason(lee, "abuse")).isEqualTo(new AdminMemberSanctionsResponse.ReasonCount("abuse", "욕설·비방", false, 1, "3d"));
        assertThat(reason(lee, "spam").recommendedPeriod()).isEqualTo("1d");
        assertThat(reason(lee, "sexual")).isEqualTo(new AdminMemberSanctionsResponse.ReasonCount("sexual", "선정적 게시물", true, 0, "7d"));
        assertThat(reason(kim, "abuse").recentCount()).isZero();
    }

    @Test
    @DisplayName("1년보다 오래된 제재와 오처분 취소는 권장 기간 횟수·최근 1년 전체 위반 수에 넣지 않고, 감경은 넣는다. 전체 위반 횟수에는 오래된 것도 남는다")
    void 권장_기간_횟수_기준() {
        jdbcTemplate.update("UPDATE member_sanctions SET started_at = ?, ends_at = ? WHERE user_id = ?",
                LocalDateTime.now().minusYears(1).minusDays(1), LocalDateTime.now().minusYears(1), lee);
        entityManager.clear();
        assertThat(reason(lee, "abuse").recentCount()).isZero();
        assertThat(reason(lee, "abuse").recommendedPeriod()).isEqualTo("1d");
        assertThat(memberAdminService.getSanctions(lee).violationCount()).isEqualTo(1);
        assertThat(memberAdminService.getSanctions(lee).recentViolationCount()).isZero();

        sanction(kim, "7d", "privacy", null);
        release(kim, "canceled");
        assertThat(reason(kim, "privacy").recentCount()).isZero();

        sanction(kim, "7d", "privacy", null);
        release(kim, "early");
        assertThat(reason(kim, "privacy").recentCount()).isEqualTo(1);
        assertThat(reason(kim, "privacy").recommendedPeriod()).isEqualTo("30d");

        // 사유가 달라도 최근 1년 전체 위반 수에는 모두 들어간다(권장 기간은 사유별)
        sanction(kim, "1d", "spam", null);
        release(kim, "early");
        assertThat(memberAdminService.getSanctions(kim).recentViolationCount()).isEqualTo(2);
        assertThat(reason(kim, "spam").recommendedPeriod()).isEqualTo("3d");
    }

    @Test
    @DisplayName("일찍 풀기: 감경은 위반 횟수에 넣고 오처분 취소는 뺀다. 이력에는 둘 다 남고, 다시 풀 수 없다")
    void 일찍_풀기() {
        release(lee, "early");
        assertThat(memberService.findSuspension(lee)).isEmpty();
        assertThat(latest(lee).releaseTypeLabel()).isEqualTo("감경");
        assertThat(latest(lee).releasedAt()).isNotNull();
        assertError(() -> release(lee, "canceled"), MemberErrorCode.MEMBER_SANCTION_ENDED);

        sanction(lee, "30d", "spam", null);
        release(lee, " Canceled ");
        AdminMemberSanctionsResponse history = memberAdminService.getSanctions(lee);
        assertThat(history.sanctions()).extracting(AdminMemberSanctionsResponse.Entry::releaseType).containsExactly("canceled", "early");
        assertThat(history.violationCount()).isEqualTo(1);
        assertThat(ids("suspended", null)).isEmpty();
    }

    @Test
    @DisplayName("제한할 수 없는 회원: 없거나 탈퇴했으면 MEMBER_NOT_FOUND, 관리자는 MEMBER_ADMIN_SUSPENSION, 이미 제한 중이면 MEMBER_ALREADY_SANCTIONED")
    void 제한할_수_없는_회원() {
        assertError(() -> sanction(-1L, "1d", "abuse", null), MemberErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> sanction(withdrawn, "1d", "abuse", null), MemberErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> memberAdminService.getSanctions(withdrawn), MemberErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> sanction(admin, "1d", "abuse", null), MemberErrorCode.MEMBER_ADMIN_SUSPENSION);
        assertError(() -> sanction(lee, "1d", "abuse", null), MemberErrorCode.MEMBER_ALREADY_SANCTIONED);
        assertThat(memberAdminService.getSanctions(lee).sanctions()).hasSize(1);
    }

    @Test
    @DisplayName("잘못된 값: 기간·사유·푸는 이유가 목록에 없거나, 기타인데 내용이 없거나, 내용이 500자를 넘거나 제어 문자가 있으면 거절한다")
    void 잘못된_값() {
        for (String value : new String[] {null, "", "2d"}) {
            assertError(() -> sanction(kim, value, "abuse", null), MemberErrorCode.MEMBER_INVALID_SANCTION_PERIOD);
            assertError(() -> sanction(kim, "1d", value, null), MemberErrorCode.MEMBER_INVALID_SANCTION_REASON);
            assertError(() -> release(lee, value), MemberErrorCode.MEMBER_INVALID_RELEASE_TYPE);
        }
        assertError(() -> sanction(kim, "1d", "etc", " \u200B "), MemberErrorCode.MEMBER_SANCTION_DETAIL_REQUIRED);
        assertError(() -> sanction(kim, "1d", "etc", "가".repeat(501)), MemberErrorCode.MEMBER_INVALID_SANCTION_DETAIL);
        assertError(() -> sanction(kim, "1d", "etc", "가\u0000나"), MemberErrorCode.MEMBER_INVALID_SANCTION_DETAIL);
        assertThat(memberAdminService.getSanctions(kim).sanctions()).isEmpty();

        sanction(kim, "1d", "etc", "가".repeat(500));
        assertThat(latest(kim).detail()).hasSize(500);
    }

    @Test
    @DisplayName("다른 회원의 제재 id로는 풀 수 없다")
    void 다른_회원의_제재() {
        assertError(() -> memberAdminService.releaseSanction(kim, latest(lee).id(), admin, "early"),
                MemberErrorCode.MEMBER_SANCTION_NOT_FOUND);
        assertThat(memberService.findSuspension(lee)).isPresent();
    }
}
