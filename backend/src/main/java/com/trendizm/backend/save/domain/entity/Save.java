package com.trendizm.backend.save.domain.entity;

import com.trendizm.backend.global.entity.BaseCreatedEntity;
import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * saves 테이블. 회원이 저장(찜)한 콘텐츠. 한 회원이 같은 콘텐츠는 한 번만 저장한다.
 * target_id는 종류(target_content)마다 다른 테이블을 가리켜서 FK를 두지 않는다. 대상이 숨겨지면 목록에서 볼 수 없는 글로 보인다.
 * 서비스에서는 동시에 눌러도 한 줄만 생기도록 SaveRepository.insertIfAbsent로 만든다 (create는 테스트·직접 생성용).
 */
@Entity
@Table(name = "saves",
        uniqueConstraints = @UniqueConstraint(name = "uk_saves_user_target",
                columnNames = {"user_id", "target_content", "target_id"}),
        indexes = @Index(name = "idx_saves_user_created", columnList = "user_id, created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Save extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SaveTargetContent targetContent;

    @Column(nullable = false)
    private Long targetId;

    private Save(Long userId, SaveTargetContent targetContent, Long targetId) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.targetContent = Objects.requireNonNull(targetContent, "targetContent");
        this.targetId = Objects.requireNonNull(targetId, "targetId");
    }

    public static Save create(Long userId, SaveTargetContent targetContent, Long targetId) {
        return new Save(userId, targetContent, targetId);
    }
}
