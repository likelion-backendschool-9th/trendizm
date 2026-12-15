package com.trendizm.backend.lookup.application.dto.command;

/** 내 의견 수정 */
public record UpdateMemeInterpretationCommand(Long interpretationId, Long userId, String meaning, String content) {
}
