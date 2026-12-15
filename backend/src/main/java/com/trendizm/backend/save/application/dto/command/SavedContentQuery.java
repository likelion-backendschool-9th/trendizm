package com.trendizm.backend.save.application.dto.command;

import com.trendizm.backend.save.domain.enums.SaveTargetContent;

/** 내 저장 목록 조회 조건. type이 null이면 전체다 */
public record SavedContentQuery(Long userId, SaveTargetContent type, int page, int size) {
}
