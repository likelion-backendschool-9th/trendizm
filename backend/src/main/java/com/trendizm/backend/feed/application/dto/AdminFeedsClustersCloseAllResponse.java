package com.trendizm.backend.feed.application.dto;

/** 조건에 맞는 클러스터를 한 번에 바꾼 결과. changed는 실제로 공개 여부가 바뀐 개수다 */
public record AdminFeedsClustersCloseAllResponse(int changed) {
}
