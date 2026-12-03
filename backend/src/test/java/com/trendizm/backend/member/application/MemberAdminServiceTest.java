package com.trendizm.backend.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.member.application.dto.MemberAdminStats;
import com.trendizm.backend.member.application.dto.MemberAdminSummary;
import com.trendizm.backend.member.application.dto.RegisterMemberCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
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
    private MemberAdminStats before;

    /** 활성(김밈), 이용 제한(Lee_100%), 관리자, 탈퇴 회원을 이 순서로 만든다 */
    @BeforeEach
    void setUp() {
        before = memberAdminService.getStats();
        kim = register("Kim.Meme@test.com", "김밈");
        lee = register("lee@example.org", "Lee_100%");
        memberAdminService.changeSuspension(lee, true);
        admin = register("boss@test.com", "운영자");
        withdrawn = register("gone@test.com", "떠난김밈");
        memberService.withdraw(withdrawn, Instant.now());
        entityManager.flush();
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin);
        entityManager.clear();
    }

    private Long register(String email, String nickname) {
        return memberService.register(new RegisterMemberCommand(email, "encoded", nickname, false));
    }

    private List<Long> ids(String status, String keyword) {
        return members(status, keyword).stream().map(MemberAdminSummary::id).toList();
    }

    /** 커밋하는 다른 테스트가 남긴 회원이 있어도 되도록, 여기서 만든 회원만 본다 */
    private List<MemberAdminSummary> members(String status, String keyword) {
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
        List<MemberAdminSummary> members = members("all", null);

        assertThat(members).extracting(MemberAdminSummary::id).containsExactly(admin, lee, kim);
        assertThat(members).extracting(MemberAdminSummary::admin).containsExactly(true, false, false);
        assertThat(members).extracting(MemberAdminSummary::suspended).containsExactly(false, true, false);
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
                .extracting(MemberAdminSummary::id).containsExactly(istanbul);
    }

    @Test
    @DisplayName("회원 수: 탈퇴한 회원은 세지 않는다")
    void 회원_수() {
        assertThat(memberAdminService.getStats()).isEqualTo(
                new MemberAdminStats(before.total() + 3, before.active() + 2, before.suspended() + 1));
    }

    @Test
    @DisplayName("이용 제한과 해제: 회원 정보에 바로 반영되고, 이미 그 상태면 그대로다")
    void 이용_제한() {
        memberAdminService.changeSuspension(kim, true);
        memberAdminService.changeSuspension(kim, true);
        assertThat(memberService.getMember(kim).suspended()).isTrue();

        memberAdminService.changeSuspension(kim, false);
        memberAdminService.changeSuspension(kim, false);
        assertThat(memberService.getMember(kim).suspended()).isFalse();
    }

    @Test
    @DisplayName("없거나 탈퇴한 회원이면 MEMBER_NOT_FOUND, 관리자를 제한하려 하면 MEMBER_ADMIN_SUSPENSION")
    void 이용_제한_실패() {
        assertError(() -> memberAdminService.changeSuspension(-1L, true), MemberErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> memberAdminService.changeSuspension(withdrawn, true), MemberErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> memberAdminService.changeSuspension(admin, true), MemberErrorCode.MEMBER_ADMIN_SUSPENSION);
        assertThat(memberService.getMember(admin).suspended()).isFalse();
    }

    @Test
    @DisplayName("DB에서 관리자가 제한된 상태였어도 해제는 할 수 있다")
    void 제한된_관리자_해제() {
        jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", admin);
        entityManager.clear();

        memberAdminService.changeSuspension(admin, false);

        assertThat(memberService.getMember(admin).suspended()).isFalse();
    }
}
