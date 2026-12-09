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
 * item_likes 테이블. 추천 아이템에 누른 "추천해요". 한 회원이 한 아이템에 한 번만 누른다.
 * 열어 본(잠금 해제한) 회원만 누를 수 있고, 등록자는 자기 아이템에 누를 수 없다(서비스에서 검사).
 * 서비스에서는 동시에 눌러도 한 줄만 생기도록 ItemLikeRepository.insertIfAbsent로 만든다 (create는 테스트·직접 생성용).
 */
@Entity
@Table(name = "item_likes",
        uniqueConstraints = @UniqueConstraint(name = "uk_item_likes_item_user", columnNames = {"item_id", "user_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItemLike extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private Long userId;

    private ItemLike(Long itemId, Long userId) {
        this.itemId = Objects.requireNonNull(itemId, "itemId");
        this.userId = Objects.requireNonNull(userId, "userId");
    }

    public static ItemLike create(Long itemId, Long userId) {
        return new ItemLike(itemId, userId);
    }
}
