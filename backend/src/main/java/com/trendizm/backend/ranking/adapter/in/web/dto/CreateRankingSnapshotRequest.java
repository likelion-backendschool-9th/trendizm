package com.trendizm.backend.ranking.adapter.in.web.dto;

import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 편집판의 '새 컬렉션 일자 추가' 뒤 '적용'(관리자). 새 수집분의 순위를 1위부터 보낸다. 수집 시각은 서버가 정한다.
 * 예: { "rankings": [ { "keyword": "두쫀쿠", "links": [ { "title": "...", "url": "https://..." } ] } ] }
 * 모두 새로 만드는 것이라 순위·링크에 id를 넣지 않는다(넣으면 400 RANKING_LIST_INVALID)
 */
public record CreateRankingSnapshotRequest(
        @NotEmpty(message = "순위를 하나 이상 넣어 주세요.")
        @Size(max = SaveRankingBoardRequest.MAX_RANKINGS, message = "순위는 10개까지 저장할 수 있습니다.")
        List<@NotNull(message = "순위가 비어 있습니다.") @Valid RankingBoardItem> rankings
) {

    public List<RankingDraft> toDrafts() {
        return rankings.stream().map(RankingBoardItem::toDraft).toList();
    }
}
