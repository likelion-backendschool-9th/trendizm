package com.trendizm.backend.member.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.member.domain.enums.MemberStatus;
import com.trendizm.backend.member.domain.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/**
 * users 테이블. 스프링 시큐리티의 User 클래스와 헷갈리지 않게 클래스 이름은 Member로 한다.
 * 탈퇴는 소프트 삭제다: deletedAt이 비어 있으면 활동 중, 값이 있으면 탈퇴 시각.
 * 탈퇴 후 RESTORE_PERIOD(30일) 안에는 로그인해서 복구할 수 있다. 30일이 지나면 스케줄러가 이메일·닉네임·비밀번호를
 * 익명값으로 바꾼다(anonymize). 행은 남겨서 작성한 글·포인트 내역의 user_id가 그대로 이어진다.
 * 바뀐 칼럼만 저장한다(@DynamicUpdate). 모든 칼럼을 저장하면, 회원이 닉네임을 바꾸는 사이 관리자가 이용을 제한했을 때
 * 제한이 풀리거나 반대로 방금 바꾼 비밀번호가 옛것으로 돌아간다.
 */
@Entity
@DynamicUpdate
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseTimeEntity {

    /** 탈퇴 후 복구할 수 있는 기간 */
    public static final Duration RESTORE_PERIOD = Duration.ofDays(30);

    /**
     * 익명화한 회원의 이메일·닉네임 앞부분. 뒤에 회원 id를 붙여 겹치지 않게 한다.
     * 이메일은 @가 없고 닉네임은 공백이 있어서, 회원가입·닉네임 변경 검증(@Email, NicknamePattern)으로는 만들 수 없는 값이다.
     * 그래서 실제 회원의 이메일·닉네임과 겹칠 일이 없다
     */
    public static final String ANONYMIZED_EMAIL_PREFIX = "withdrawn-";
    public static final String ANONYMIZED_NICKNAME_PREFIX = "탈퇴회원 ";

    /** 익명화한 회원의 비밀번호. BCrypt 형식이 아니라 어떤 비밀번호와도 일치하지 않는다(로그인 불가) */
    static final String UNUSABLE_PASSWORD = "!anonymized";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    /** 암호화한 값만 저장한다. 평문 비밀번호를 넣지 않는다 */
    @Column(nullable = false)
    private String password;

    @Column(nullable = false, unique = true, length = 30)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Role role;

    /** 서비스 알림 수신 여부 */
    @Column(nullable = false)
    private boolean notify;

    /** 마케팅 정보 수신 동의 */
    @Column(nullable = false)
    private boolean marketingAgreed;

    /** 관리자 이용 제한 상태. 탈퇴는 deletedAt으로 따로 관리한다 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MemberStatus status;

    private LocalDateTime deletedAt;

    /**
     * 비밀번호를 바꾼 시각. 이 시각보다 먼저 로그인한 기기의 리프레시 토큰은 재발급을 막는다(모든 기기 로그아웃).
     * 시간대 영향을 받지 않게 Instant(UTC 기준 시점)로 저장한다. 비밀번호를 바꾼 적이 없으면 null
     */
    private Instant credentialsChangedAt;

    /** 탈퇴 30일 뒤 개인정보를 익명값으로 바꾼 시각. 익명화하지 않았으면 null */
    private Instant anonymizedAt;

    private Member(String email, String password, String nickname, boolean marketingAgreed) {
        this.email = email;
        this.password = password;
        this.nickname = nickname;
        this.role = Role.USER;
        this.notify = true;
        this.marketingAgreed = marketingAgreed;
        this.status = MemberStatus.ACTIVE;
    }

    /**
     * 회원가입. encodedPassword는 PasswordEncoder로 암호화한 값이어야 한다.
     * 이메일은 normalizeEmail로 바꿔 저장하고, 닉네임은 앞뒤 공백을 지운다.
     */
    public static Member create(String email, String encodedPassword, String nickname, boolean marketingAgreed) {
        return new Member(normalizeEmail(email), encodedPassword, nickname.strip(), marketingAgreed);
    }

    /**
     * 이메일 비교용 표준 형태: 앞뒤 공백 제거 + 소문자.
     * A@Test.com과 a@test.com을 같은 회원으로 본다. 이메일로 조회할 때도 이 값으로 찾는다.
     */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * 비밀번호 변경. encodedPassword는 PasswordEncoder로 암호화한 값이어야 한다.
     * changedAt 이전에 로그인한 기기는 재발급이 막혀 다시 로그인해야 한다
     */
    public void changePassword(String encodedPassword, Instant changedAt) {
        this.password = encodedPassword;
        this.credentialsChangedAt = changedAt;
    }

    /** 탈퇴. 이미 탈퇴했으면 처음 탈퇴 시각을 그대로 둔다 */
    public void withdraw() {
        withdraw(Instant.now());
    }

    /**
     * 탈퇴. 탈퇴 시각을 비밀번호 바꾼 시각처럼 기록해서, 복구하더라도 탈퇴 전에 로그인해 둔 기기는 다시 로그인해야 한다.
     * 이미 탈퇴했으면 아무것도 바꾸지 않는다(처음 탈퇴 시각 유지)
     */
    public void withdraw(Instant withdrawnAt) {
        if (deletedAt == null) {
            deletedAt = LocalDateTime.ofInstant(withdrawnAt, ZoneId.systemDefault());
            credentialsChangedAt = withdrawnAt;
        }
    }

    /** 닉네임 변경. 중복·형식 검사는 서비스와 요청 검증이 먼저 한다 */
    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    /** 수신 설정 변경. null이면 그 항목은 그대로 둔다 */
    public void changeSettings(Boolean notify, Boolean marketingAgreed) {
        if (notify != null) {
            this.notify = notify;
        }
        if (marketingAgreed != null) {
            this.marketingAgreed = marketingAgreed;
        }
    }

    /** 탈퇴 취소(복구). 탈퇴하지 않았으면 아무것도 바꾸지 않는다 */
    public void restore() {
        deletedAt = null;
    }

    /** 복구할 수 있는 마지막 시각(탈퇴 시각 + 30일). 탈퇴하지 않았으면 null */
    public Instant getRestoreDeadline() {
        if (deletedAt == null) {
            return null;
        }
        return deletedAt.atZone(ZoneId.systemDefault()).toInstant().plus(RESTORE_PERIOD);
    }

    public boolean isWithdrawn() {
        return deletedAt != null;
    }

    /**
     * 탈퇴 30일 뒤 개인정보를 지운다. 이메일·닉네임은 id를 붙인 익명값으로, 비밀번호는 로그인할 수 없는 값으로 바꾸고
     * 알림·마케팅 수신을 끈다. 이메일이 바뀌어 로그인할 수 없으므로 복구도 할 수 없다.
     * 탈퇴하지 않았거나 이미 익명화했으면 아무것도 바꾸지 않는다. 저장된 회원(id 있음)에만 쓴다
     */
    public void anonymize(Instant anonymizedAt) {
        if (deletedAt == null || this.anonymizedAt != null) {
            return;
        }
        this.email = ANONYMIZED_EMAIL_PREFIX + id;
        this.nickname = ANONYMIZED_NICKNAME_PREFIX + id;
        this.password = UNUSABLE_PASSWORD;
        this.notify = false;
        this.marketingAgreed = false;
        this.anonymizedAt = anonymizedAt;
    }

    public boolean isAnonymized() {
        return anonymizedAt != null;
    }

    /** 관리자 이용 제한. 관리자가 풀 때까지다(unsuspend) */
    public void suspend() {
        this.status = MemberStatus.SUSPENDED;
    }

    /** 이용 제한 해제 */
    public void unsuspend() {
        this.status = MemberStatus.ACTIVE;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isSuspended() {
        return status == MemberStatus.SUSPENDED;
    }
}
