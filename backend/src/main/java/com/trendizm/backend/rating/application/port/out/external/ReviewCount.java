package com.trendizm.backend.rating.application.port.out.external;

/** 작성자별 후기 수 (묶음 조회 결과) */
public record ReviewCount(Long userId, long count) {
}
