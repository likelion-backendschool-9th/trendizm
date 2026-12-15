package com.trendizm.backend.lookup.application.port.out.external;

import com.trendizm.backend.lookup.domain.enums.MemeStatus;

/** 상태별 문서 수 (묶음 조회 결과) */
public record MemeStatusCount(MemeStatus status, long count) {
}
