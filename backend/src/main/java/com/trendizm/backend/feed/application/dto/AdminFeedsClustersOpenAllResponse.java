package com.trendizm.backend.feed.application.dto;

/**
 * POST /api/admin/feeds/clusters/open-all 응답. 전체 비공개(POST /api/admin/feeds/clusters/close-all)와 같은 모양이다.
 * 조건에 맞는 클러스터를 한 번에 바꾼 결과. changed는 실제로 공개 여부가 바뀐 개수다
 */
public record AdminFeedsClustersOpenAllResponse(int changed) {
}
