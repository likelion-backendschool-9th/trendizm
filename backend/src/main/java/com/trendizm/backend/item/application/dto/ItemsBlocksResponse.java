package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.ItemUserBlock;
import java.time.LocalDateTime;

/**
 * 내 차단 목록의 한 줄. id는 차단 해제(DELETE /api/items/blocks/{id})에 쓰는 차단 번호이고, 회원 id는 내보내지 않는다.
 * 닉네임은 서비스에서 채운다: from(block).withNickname(...). 차단된 회원이 탈퇴했으면 "탈퇴한 회원"이다
 */
public record ItemsBlocksResponse(Long id, String nickname, LocalDateTime blockedAt) {

    public static ItemsBlocksResponse from(ItemUserBlock block) {
        return new ItemsBlocksResponse(block.getId(), null, block.getCreatedAt());
    }

    public ItemsBlocksResponse withNickname(String nickname) {
        return new ItemsBlocksResponse(id, nickname, blockedAt);
    }
}
