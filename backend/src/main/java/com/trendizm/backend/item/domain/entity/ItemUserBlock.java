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
 * item_user_blocks 테이블. 트렌드 아이템 안에서의 회원 차단. 차단한 회원(blockerId)의 아이템 화면에서
 * 차단된 회원(blockedId)의 질문 글·추천 아이템은 목록에서 빠지고 댓글은 가려진다. 상대방에게는 알리지 않는다.
 * 서비스에서는 동시에 눌러도 한 줄만 생기도록 ItemUserBlockRepository.insertIfAbsent로 만든다 (create는 테스트·직접 생성용).
 */
@Entity
@Table(name = "item_user_blocks",
        uniqueConstraints = @UniqueConstraint(columnNames = {"blocker_id", "blocked_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItemUserBlock extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 차단한 회원 */
    @Column(nullable = false)
    private Long blockerId;

    /** 차단된 회원 */
    @Column(nullable = false)
    private Long blockedId;

    private ItemUserBlock(Long blockerId, Long blockedId) {
        this.blockerId = Objects.requireNonNull(blockerId, "blockerId");
        this.blockedId = Objects.requireNonNull(blockedId, "blockedId");
    }

    public static ItemUserBlock create(Long blockerId, Long blockedId) {
        return new ItemUserBlock(blockerId, blockedId);
    }
}
