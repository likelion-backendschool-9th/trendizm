package com.trendizm.backend.member.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * member_further_answers 테이블. 회원이 고른 사용자화 정보 선택지 하나가 행 하나다 (#142).
 * 저장할 때마다 그 회원의 행을 모두 지우고 새로 넣는다. 탈퇴 30일 뒤 익명화할 때 모두 지운다(연령대·성별 같은 개인정보라서).
 */
@Entity
@Table(name = "member_further_answers",
        uniqueConstraints = @UniqueConstraint(name = "uk_member_further_answers",
                columnNames = {"user_id", "option_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberFurtherAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 답한 회원 (users.id) */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 고른 선택지 (further_question_options.id) */
    @Column(name = "option_id", nullable = false)
    private Long optionId;

    public static MemberFurtherAnswer create(Long userId, Long optionId) {
        MemberFurtherAnswer answer = new MemberFurtherAnswer();
        answer.userId = Objects.requireNonNull(userId, "userId");
        answer.optionId = Objects.requireNonNull(optionId, "optionId");
        return answer;
    }
}
