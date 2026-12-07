package com.trendizm.backend.feed.adapter.in.web.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 클러스터 공개·비공개 요청. 예: { "clusterIds": [1, 2, 3] } */
public record ClusterIdsRequest(
        @NotEmpty(message = "클러스터를 하나 이상 골라 주세요.")
        @Size(max = 100, message = "클러스터는 한 번에 100개까지 바꿀 수 있습니다.")
        List<@NotNull(message = "클러스터 id가 비어 있습니다.") Long> clusterIds
) {
}
