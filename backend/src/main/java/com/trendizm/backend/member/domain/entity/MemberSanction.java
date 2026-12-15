package com.trendizm.backend.member.domain.entity;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.member.domain.enums.SanctionReason;
import com.trendizm.backend.member.domain.enums.SanctionReleaseType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원 이용 제한(제재). 제재 한 번이 행 하나고, 기간이 끝나거나 일찍 풀어도 지우지 않아 그대로 제재 이력이 된다.
 * 회원의 이용이 제한됐는지는 이 테이블로만 판단한다(users.status는 쓰지 않는다): 일찍 풀지 않았고, 영구이거나 끝나는 시각 전이면 제한 중.
 * 그래서 기간이 끝나면 스케줄러 없이 저절로 풀린다.
 */
@Entity
@Table(name = "member_sanctions",
        indexes = @Index(name = "idx_member_sanctions_user", columnList = "user_id, started_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberSanction {

    /** detail 칼럼 길이 */
    public static final int MAX_DETAIL_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 제재받은 회원 id (users.id) */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SanctionReason reason;

    /** 구체적인 위반 내용. 제재받은 회원에게도 보여 준다. 사유가 기타면 필수, 그 외에는 없으면 null */
    @Column(length = MAX_DETAIL_LENGTH)
    private String detail;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    /** 제한이 끝나는 시각. null이면 영구 */
    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    /** 제재한 관리자 id (users.id) */
    @Column(name = "admin_id", nullable = false)
    private Long adminId;

    /** 관리자가 일찍 푼 시각. 일찍 풀지 않았으면 null */
    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    /** 일찍 푼 이유. releasedAt과 함께 채운다 */
    @Enumerated(EnumType.STRING)
    @Column(name = "release_type", length = 30)
    private SanctionReleaseType releaseType;

    /** 일찍 푼 관리자 id (users.id) */
    @Column(name = "released_by")
    private Long releasedBy;

    private MemberSanction(Long userId, SanctionReason reason, String detail, LocalDateTime startedAt,
                           LocalDateTime endsAt, Long adminId) {
        this.userId = userId;
        this.reason = reason;
        this.detail = detail;
        this.startedAt = startedAt;
        this.endsAt = endsAt;
        this.adminId = adminId;
    }

    /** endsAt이 null이면 영구. 내용 검사(기타면 필수 등)는 서비스에서 하고, 여기서는 빈 내용을 null로만 바꾼다 */
    public static MemberSanction create(Long userId, SanctionReason reason, String detail, LocalDateTime startedAt,
                                        LocalDateTime endsAt, Long adminId) {
        Objects.requireNonNull(userId, "제재받은 회원 id는 필수입니다");
        Objects.requireNonNull(reason, "제재 사유는 필수입니다");
        Objects.requireNonNull(startedAt, "제한 시작 시각은 필수입니다");
        Objects.requireNonNull(adminId, "제재한 관리자 id는 필수입니다");
        if (endsAt != null && !endsAt.isAfter(startedAt)) {
            throw new IllegalArgumentException("끝나는 시각은 시작 시각보다 뒤여야 합니다: " + endsAt);
        }
        return new MemberSanction(userId, reason, normalizeDetail(detail), startedAt, endsAt, adminId);
    }

    /** 앞뒤 공백을 지운다. 눈에 보이는 글자가 없으면 쓰지 않은 것으로 보고 null */
    public static String normalizeDetail(String detail) {
        if (detail == null || !detail.matches(TextPattern.HAS_VISIBLE)) {
            return null;
        }
        return detail.strip();
    }

    /** now에 이용이 제한된 상태인지. 끝나는 시각이 되면 바로 풀린다 */
    public boolean isActive(LocalDateTime now) {
        return releasedAt == null && (endsAt == null || endsAt.isAfter(now));
    }

    /** 관리자가 일찍 푼다. 제한 중인지(isActive)는 서비스가 먼저 확인한다 */
    public void release(SanctionReleaseType releaseType, Long releasedBy, LocalDateTime releasedAt) {
        Objects.requireNonNull(releaseType, "일찍 푼 이유는 필수입니다");
        Objects.requireNonNull(releasedBy, "일찍 푼 관리자 id는 필수입니다");
        Objects.requireNonNull(releasedAt, "일찍 푼 시각은 필수입니다");
        this.releaseType = releaseType;
        this.releasedBy = releasedBy;
        this.releasedAt = releasedAt;
    }

    /** 위반 횟수에 넣는지. 잘못 제한해서 취소한 것만 뺀다 */
    public boolean isViolation() {
        return releaseType != SanctionReleaseType.CANCELED;
    }
}
