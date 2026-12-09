package com.trendizm.backend.member.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * user_profile_attributes 테이블. 회원 정보 항목 하나가 행 하나다 (예: ageGroup, gender, hobbies).
 * 사용자화 정보 질문(further_questions)의 code와 같은 이름을 쓰지만 테이블끼리 연결하지는 않는다.
 * 질문을 고치거나 지워도 이 항목과 회원 값(user_profile_values)은 그대로 남는다.
 */
@Entity
@Table(name = "user_profile_attributes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfileAttribute {

    public static final int MAX_ATTRIBUTE_LENGTH = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = MAX_ATTRIBUTE_LENGTH)
    private String attribute;

    public static UserProfileAttribute create(String attribute) {
        UserProfileAttribute entity = new UserProfileAttribute();
        entity.attribute = Objects.requireNonNull(attribute, "attribute");
        return entity;
    }
}
