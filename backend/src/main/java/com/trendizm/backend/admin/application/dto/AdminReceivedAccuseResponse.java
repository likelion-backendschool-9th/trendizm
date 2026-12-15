package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.accuse.application.dto.ReceivedAccuseResponse;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import java.time.LocalDateTime;

/**
 * 관리자 회원 상세의 받은 신고 한 건.
 * - type: 신고된 글의 종류 slug(신고 내역과 같다. 예: meme-interpretations). 알 수 없는 대상이면 null
 * - reason: 신고 사유 slug(예: hate)
 * - status: open(처리 대기) 또는 처리 결과 slug(dismissed, hidden, warned, deleted, ad_marked).
 *   처리 결과를 남기기 전(close_action 칼럼이 생기기 전)에 닫은 신고는 closed
 * - contentPreview: 신고 당시 글 앞부분(PREVIEW_LENGTH자, 넘으면 …). 남기지 않았으면 null
 */
public record AdminReceivedAccuseResponse(
        Long id,
        String type,
        String reason,
        String status,
        String contentPreview,
        LocalDateTime createdAt,
        LocalDateTime closedAt
) {
    public static final int PREVIEW_LENGTH = 200;

    public static AdminReceivedAccuseResponse of(ReceivedAccuseResponse accuse) {
        String status = accuse.closedAt() == null ? "open"
                : accuse.closeAction() == null ? "closed" : accuse.closeAction();
        return new AdminReceivedAccuseResponse(
                accuse.id(),
                AccuseTargetType.fromTableName(accuse.target()).map(AccuseTargetType::slug).orElse(null),
                accuse.reason(),
                status,
                preview(accuse.targetContent()),
                accuse.createdAt(),
                accuse.closedAt());
    }

    /** 이모지(UTF-16 두 칸)를 반으로 자르지 않는다 */
    private static String preview(String content) {
        if (content == null || content.length() <= PREVIEW_LENGTH) {
            return content;
        }
        int end = Character.isHighSurrogate(content.charAt(PREVIEW_LENGTH - 1)) ? PREVIEW_LENGTH - 1 : PREVIEW_LENGTH;
        return content.substring(0, end) + "…";
    }
}
