package com.trendizm.backend.rating.application.dto.command;

/**
 * 후기 신고. reviewId는 신고하는 후기의 id(ratings.id)다.
 * reason은 "sexual", "hate", "ad", "false_info", "etc" 중 하나, description은 없으면 null
 */
public record CreateRatingAccuseCommand(
        Long reviewId,
        Long userId,
        String reason,
        String description
) {
}
