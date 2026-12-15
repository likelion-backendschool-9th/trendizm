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
 * user_profile_values 테이블. 회원의 "항목 = 값" 하나가 행 하나다 (예: 7번 회원, ageGroup, 20대 초반).
 * 취미처럼 여러 개 고르는 항목은 같은 항목에 여러 행이 된다(unique는 회원·항목·값).
 * 값은 고른 선택지의 이름 글자를 그대로 저장한다. 선택지 행과 연결하지 않아서, 질문을 고쳐도 저장된 값은 바뀌지 않는다.
 * "응답하지 않음"류는 저장하지 않는다(행이 없으면 답하지 않은 것).
 * 탈퇴 30일 뒤 익명화할 때 모두 지운다(연령대·성별 같은 개인정보라서).
 */
@Entity
@Table(name = "user_profile_values",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_profile_values",
                columnNames = {"user_id", "attribute_id", "`value`"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfileValue {

    public static final int MAX_VALUE_LENGTH = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 회원 (users.id) */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 항목 (user_profile_attributes.id) */
    @Column(name = "attribute_id", nullable = false)
    private Long attributeId;

    /** value는 H2(테스트 DB)의 예약어라 칼럼 이름을 따옴표로 감싼다. PostgreSQL에서는 따옴표가 있어도 같은 value 칼럼이다 */
    @Column(name = "`value`", nullable = false, length = MAX_VALUE_LENGTH)
    private String value;

    public static UserProfileValue create(Long userId, Long attributeId, String value) {
        UserProfileValue entity = new UserProfileValue();
        entity.userId = Objects.requireNonNull(userId, "userId");
        entity.attributeId = Objects.requireNonNull(attributeId, "attributeId");
        entity.value = Objects.requireNonNull(value, "value");
        return entity;
    }
}
