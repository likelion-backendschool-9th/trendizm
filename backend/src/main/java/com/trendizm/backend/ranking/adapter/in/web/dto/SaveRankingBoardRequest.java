package com.trendizm.backend.ranking.adapter.in.web.dto;

import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 편집판 위쪽 '적용'(관리자). 가장 최근 스냅샷의 1~10위를 바꾼 뒤의 모습으로 모두 보낸다. 목록의 순서가 순위다.
 * 예: { "collectedAt": "2026-12-01T11:43:00", "rankings": [ { "id": 12, "keyword": "두쫀쿠", "links": [...] }, ... ] }
 * collectedAt은 고친 스냅샷의 수집 시각(조회 응답의 collectedAt 그대로)이다. 그사이 새 수집분이 올라왔으면 저장하지 않는다.
 * 비어 있는 순위는 넣지 않는다. 10개보다 적게 보내도 된다
 */
public record SaveRankingBoardRequest(
        @NotNull(message = "고친 순위의 수집 시각(collectedAt)을 보내 주세요.")
        LocalDateTime collectedAt,

        @NotNull(message = "순위 목록(rankings)을 보내 주세요.")
        @Size(max = MAX_RANKINGS, message = "순위는 10개까지 저장할 수 있습니다.")
        List<@NotNull(message = "순위가 비어 있습니다.") @Valid RankingBoardItem> rankings
) {

    /** 편집판의 순위 수(1~10위). 조회 응답(GET /api/admin/rankings)은 10위 밖까지 주지만, 편집판은 1~10위만 고친다 */
    public static final int MAX_RANKINGS = 10;

    public List<RankingDraft> toDrafts() {
        return rankings.stream().map(RankingBoardItem::toDraft).toList();
    }
}
