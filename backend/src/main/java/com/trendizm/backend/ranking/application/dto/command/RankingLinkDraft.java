package com.trendizm.backend.ranking.application.dto.command;

/** 관리자 편집판 저장·새 수집분의 링크 하나. id가 있으면 그 링크를 고치고, 없으면 새로 만든다. title은 없을 수 있다 */
public record RankingLinkDraft(Long id, String title, String url) {
}
