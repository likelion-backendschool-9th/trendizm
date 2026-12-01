package com.trendizm.backend.member.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.member.domain.enums.MemberStatus;
import com.trendizm.backend.member.domain.enums.Role;
import java.time.LocalDateTime;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class MemberTest {

    @Test
    @DisplayName("가입하면 USER 권한, 알림 수신, ACTIVE 상태, 활동 중으로 만들어진다")
    void 회원_생성() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", true);

        assertThat(member.getEmail()).isEqualTo("a@test.com");
        assertThat(member.getNickname()).isEqualTo("닉네임");
        assertThat(member.getRole()).isEqualTo(Role.USER);
        assertThat(member.isNotify()).isTrue();
        assertThat(member.isMarketingAgreed()).isTrue();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isWithdrawn()).isFalse();
    }

    @Test
    @DisplayName("이메일은 앞뒤 공백을 지우고 소문자로, 닉네임은 앞뒤 공백을 지워 저장한다")
    void 이메일_닉네임_정리() {
        Member member = Member.create("  New@Test.COM ", "encoded", " 닉네임 ", false);

        assertThat(member.getEmail()).isEqualTo("new@test.com");
        assertThat(member.getNickname()).isEqualTo("닉네임");
    }

    @Test
    @DisplayName("비밀번호를 바꾸면 새 값으로 바뀌고 바꾼 시각이 기록된다")
    void 비밀번호_변경() {
        Member member = Member.create("a@test.com", "old", "닉네임", false);
        Instant changedAt = Instant.parse("2026-11-26T09:00:00Z");

        member.changePassword("new", changedAt);

        assertThat(member.getPassword()).isEqualTo("new");
        assertThat(member.getCredentialsChangedAt()).isEqualTo(changedAt);
    }

    @Test
    @DisplayName("탈퇴하면 탈퇴 시각이 기록된다")
    void 탈퇴() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", false);

        member.withdraw();

        assertThat(member.isWithdrawn()).isTrue();
        assertThat(member.getDeletedAt()).isNotNull();
    }

    @Test
    @DisplayName("이미 탈퇴한 회원이 다시 탈퇴해도 처음 탈퇴 시각이 유지된다")
    void 중복_탈퇴() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", false);
        member.withdraw();
        LocalDateTime first = member.getDeletedAt();

        member.withdraw();

        assertThat(member.getDeletedAt()).isEqualTo(first);
    }

    @Test
    @DisplayName("탈퇴하면 탈퇴 시각이 비밀번호 바꾼 시각으로도 기록되고, 복구 기한은 30일 뒤다")
    void 탈퇴_시각과_복구_기한() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", false);
        Instant withdrawnAt = Instant.parse("2026-11-30T09:00:00Z");

        member.withdraw(withdrawnAt);

        assertThat(member.getCredentialsChangedAt()).isEqualTo(withdrawnAt);
        assertThat(member.getRestoreDeadline()).isEqualTo(Instant.parse("2026-12-30T09:00:00Z"));
    }

    @Test
    @DisplayName("복구하면 탈퇴가 취소되고 복구 기한이 없어진다")
    void 복구() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", false);
        member.withdraw(Instant.parse("2026-11-30T09:00:00Z"));

        member.restore();

        assertThat(member.isWithdrawn()).isFalse();
        assertThat(member.getRestoreDeadline()).isNull();
    }

    @Test
    @DisplayName("이용을 제한하면 SUSPENDED 상태가 된다")
    void 이용_제한() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", false);

        member.suspend();

        assertThat(member.isSuspended()).isTrue();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.SUSPENDED);
    }

    @Test
    @DisplayName("탈퇴한 회원을 익명화하면 이메일·닉네임이 id를 붙인 값으로 바뀌고 로그인할 수 없게 된다")
    void 익명화() {
        Member member = Member.create("a@test.com", "encoded", "닉네임", true);
        ReflectionTestUtils.setField(member, "id", 42L);
        member.withdraw();
        Instant now = Instant.parse("2026-12-01T00:00:00Z");

        member.anonymize(now);

        assertThat(member.getEmail()).isEqualTo("withdrawn-42");
        assertThat(member.getNickname()).isEqualTo("탈퇴회원 42");
        assertThat(member.isNotify()).isFalse();
        assertThat(member.isMarketingAgreed()).isFalse();
        assertThat(member.isAnonymized()).isTrue();
        assertThat(member.getAnonymizedAt()).isEqualTo(now);
        assertThat(new BCryptPasswordEncoder().matches("", member.getPassword())).isFalse();
        assertThat(new BCryptPasswordEncoder().matches(Member.UNUSABLE_PASSWORD, member.getPassword())).isFalse();
    }

    @Test
    @DisplayName("탈퇴하지 않은 회원은 익명화하지 않고, 이미 익명화한 회원은 다시 바꾸지 않는다")
    void 익명화_대상_아님() {
        Member active = Member.create("a@test.com", "encoded", "닉네임", false);
        active.anonymize(Instant.now());
        assertThat(active.getEmail()).isEqualTo("a@test.com");
        assertThat(active.isAnonymized()).isFalse();

        Member withdrawn = Member.create("b@test.com", "encoded", "닉네임2", false);
        ReflectionTestUtils.setField(withdrawn, "id", 7L);
        withdrawn.withdraw();
        Instant first = Instant.parse("2026-12-01T00:00:00Z");
        withdrawn.anonymize(first);
        withdrawn.anonymize(first.plusSeconds(60));
        assertThat(withdrawn.getAnonymizedAt()).isEqualTo(first);
    }
}
