package com.trendizm.backend.ranking.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * POST /api/admin/rankings/new 응답. 편집판(GET /api/admin/rankings)과 같은 값이다.
 * 플랫폼·카테고리의 가장 최근 스냅샷 하나이고, rankings는 순위 순서다.
 * platform은 slug(예: youtube), categoryId는 GET /api/rankings/tabs의 카테고리 id다. 이름은 화면에서 그 목록과 맞춰 보여 준다.
 * startedAt은 집계 기간의 시작이고 없을 수 있다. 아직 수집한 스냅샷이 없으면 startedAt·collectedAt은 null, rankings는 빈 목록이다.
 * 엔티티를 참조하지 않는 묶음 응답이라 from(entity) 없이 생성자로 만든다.
 */
public record AdminRankingsNewResponse(
        String platform,
        Long categoryId,
        LocalDateTime startedAt,
        LocalDateTime collectedAt,
        List<RankingResponse> rankings
) {

    public static AdminRankingsNewResponse of(AdminRankingsResponse value) {
        return new AdminRankingsNewResponse(value.platform(), value.categoryId(), value.startedAt(),
                value.collectedAt(), value.rankings());
    }
}
