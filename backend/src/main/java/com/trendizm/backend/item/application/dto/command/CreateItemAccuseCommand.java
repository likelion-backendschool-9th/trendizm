package com.trendizm.backend.item.application.dto.command;

/**
 * 질문 글·추천 아이템·댓글 신고. targetId는 신고하는 대상의 id다
 * (질문 글이면 item_questions.id, 추천 아이템이면 items.id, 댓글·대댓글이면 item_comments.id).
 * reason은 "sexual", "hate", "ad", "false_info", "etc" 중 하나, description은 없으면 null
 */
public record CreateItemAccuseCommand(
        Long targetId,
        Long userId,
        String reason,
        String description
) {
}
