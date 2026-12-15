package com.trendizm.backend.ranking.application.dto.command;

import java.util.List;

/**
 * 관리자 편집판 저장·새 수집분의 순위 하나(RankingEditService). 목록의 순서가 순위다(1위부터).
 * id가 있으면 그 스냅샷의 순위를 고치고, 없으면 새로 만든다. links는 표시 순서다
 */
public record RankingDraft(Long id, String keyword, List<RankingLinkDraft> links) {
}
