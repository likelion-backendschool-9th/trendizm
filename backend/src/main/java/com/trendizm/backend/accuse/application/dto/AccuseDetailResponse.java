package com.trendizm.backend.accuse.application.dto;

import com.trendizm.backend.accuse.domain.entity.Accuse;
import java.time.LocalDateTime;

/**
 * 관리자용 신고 한 건. 신고 남용을 확인할 수 있게 신고한 회원 id(userId)를 담는다(닉네임은 담지 않는다).
 * 신고한 사용자에게 주는 AccuseResponse와 달리 관리자 API에서만 내보낸다. reason은 slug(예: "hate")다.
 */
public record AccuseDetailResponse(
        Long id,
        Long userId,
        String reason,
        String description,
        LocalDateTime createdAt
) {

    public static AccuseDetailResponse from(Accuse accuse) {
        return new AccuseDetailResponse(
                accuse.getId(),
                accuse.getUserId(),
                accuse.getReason().slug(),
                accuse.getDescription(),
                accuse.getCreatedAt());
    }
}
