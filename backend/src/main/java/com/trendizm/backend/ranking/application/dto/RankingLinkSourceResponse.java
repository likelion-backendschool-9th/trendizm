package com.trendizm.backend.ranking.application.dto;

import java.time.LocalDateTime;

/**
 * 다른 도메인이 순위 링크를 수집 대상으로 쓸 때 받는 값(RankingService.getAllLinks). 트렌드 피드 수집(feed)이 쓴다.
 * 화면 응답(RankingLinkResponse)과 달리 썸네일·순서 없이 게시물 정보만 준다. 엔티티를 읽지 않고 이 칼럼만 조회해 만든다
 * (RankingLinkRepository.findAllSources).
 * - title, description: 저장할 때 다듬은 값(제어 문자 제거, 길이 제한). 없으면 null
 * - publishedAt: 한국 시각. 모르면 null
 */
public record RankingLinkSourceResponse(
        String title,
        String url,
        String description,
        LocalDateTime publishedAt
) {
}
