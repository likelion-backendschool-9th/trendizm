package com.trendizm.backend.accuse.application.dto;

import com.trendizm.backend.accuse.domain.entity.Accuse;
import java.time.LocalDateTime;

/**
 * 관리자용. 한 회원이 받은 신고 한 건(그 회원의 글이 신고된 것). 신고한 회원은 담지 않는다.
 * target·targetId는 신고된 글(테이블 이름과 id), reason은 slug(예: "hate")다.
 * targetContent는 신고 당시 대상의 글이고, 남기지 않았으면 null이다.
 * 처리된 신고면 closedAt과 closeAction(slug, 예: "hidden")이 있다. 처리 대기 중이면 둘 다 null이다
 */
public record ReceivedAccuseResponse(
        Long id,
        String target,
        Long targetId,
        String reason,
        String targetContent,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        String closeAction
) {
    public static ReceivedAccuseResponse from(Accuse accuse) {
        return new ReceivedAccuseResponse(
                accuse.getId(),
                accuse.getTarget(),
                accuse.getTargetId(),
                accuse.getReason().slug(),
                accuse.getTargetContent(),
                accuse.getCreatedAt(),
                accuse.getClosedAt(),
                accuse.getCloseAction() == null ? null : accuse.getCloseAction().slug());
    }
}
