package com.trendizm.backend.lookup.application.dto.command;

/**
 * 밈 문서·의견·댓글 신고. targetId는 신고하는 대상의 id다(문서면 memes.id, 의견이면 meme_interpretations.id, 댓글이면 meme_comments.id).
 * reason은 "sexual", "hate", "ad", "false_info", "etc" 중 하나, description은 없으면 null
 */
public record CreateMemeAccuseCommand(
        Long targetId,
        Long userId,
        String reason,
        String description
) {
}
