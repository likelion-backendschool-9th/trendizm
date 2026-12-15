package com.trendizm.backend.feed.application.port.out.external;

import com.trendizm.backend.feed.domain.enums.FeedStatus;

/** 상태별 피드 수 (FeedRepository.countGroupByStatus 결과) */
public record FeedStatusCount(FeedStatus status, long count) {
}
