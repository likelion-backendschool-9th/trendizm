package com.trendizm.backend.feed.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 회원 클러스터 설정. 바꾼 뒤의 목록 전체를 보낸다. 빈 목록이면 모두 지운다. 예: { "clusterIds": [1, 2, 3] }
 * 최대 수는 회원 클러스터 최대 수(UserCluster.MAX_PER_USER)와 같다.
 */
public record UserClustersRequest(
        @NotNull(message = "clusterIds가 없습니다.")
        @Size(max = 200, message = "클러스터는 200개까지 설정할 수 있습니다.")
        List<@NotNull(message = "클러스터 id가 비어 있습니다.")
             @Positive(message = "클러스터 id는 1 이상이어야 합니다.") Long> clusterIds
) {
}
