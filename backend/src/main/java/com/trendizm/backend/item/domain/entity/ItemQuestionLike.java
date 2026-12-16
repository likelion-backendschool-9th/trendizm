package com.trendizm.backend.item.domain.entity;

import com.trendizm.backend.global.entity.BaseCreatedEntity;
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
 * item_question_likes 테이블. 질문 글의 "좋아요". 한 회원이 한 글에 한 번만 누른다(내 글은 누를 수 없다).
 * 서비스에서는 동시에 눌러도 한 줄만 생기도록 ItemQuestionLikeRepository.insertIfAbsent로 만든다 (create는 테스트·직접 생성용).
 */
@Entity
@Table(name = "item_question_likes",
        uniqueConstraints = @UniqueConstraint(name = "uk_item_question_likes_question_user",
                columnNames = {"question_id", "user_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItemQuestionLike extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private Long userId;

    private ItemQuestionLike(Long questionId, Long userId) {
        this.questionId = Objects.requireNonNull(questionId, "questionId");
        this.userId = Objects.requireNonNull(userId, "userId");
    }

    public static ItemQuestionLike create(Long questionId, Long userId) {
        return new ItemQuestionLike(questionId, userId);
    }
}
