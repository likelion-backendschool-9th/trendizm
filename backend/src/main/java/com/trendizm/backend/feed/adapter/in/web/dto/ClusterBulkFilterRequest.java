package com.trendizm.backend.feed.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 조건에 맞는 클러스터 전체를 공개·비공개로 바꿀 때의 필터.
 * 목록(GET /api/admin/feeds/clusters)의 public·query와 같다.
 * 예: { "public": false, "query": "방어" }. 둘 다 없으면 클러스터 전부다.
 */
public record ClusterBulkFilterRequest(
        @JsonProperty("public") Boolean isPublic,
        @Size(max = 50, message = "검색어는 50자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.")
        String query
) {
}
