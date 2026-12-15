package com.trendizm.backend.item.application.port.out.external;

import com.trendizm.backend.item.domain.enums.ItemQuestionStatus;

/** 상태별 질문 글 수 (묶음 조회 결과) */
public record ItemQuestionStatusCount(ItemQuestionStatus status, long count) {
}
