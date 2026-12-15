package com.trendizm.backend.ranking.application.dto;

import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import java.time.LocalDateTime;

/**
 * PUT·DELETE /api/admin/rankings/links/{linkId}/thumbnail 응답.
 * 순위 키워드의 관련 링크. thumbnailUrl은 화면의 img src에 그대로 쓰는 주소이고, 썸네일이 없으면 null이다.
 * - thumbnail 칼럼이 저장한 파일명이면 /images/thumbs/{파일명}(한글·공백은 퍼센트 인코딩). 파일은 업로드 이미지 폴더의
 *   thumbs에 있고, 로컬은 next dev가, 운영은 proxy(nginx)가 내보낸다(AGENTS.md "업로드 파일")
 * - 예전에 넣은 이미지 주소(https://...)면 그대로 준다
 */
public record AdminRankingsLinkThumbnailResponse(
        Long id,
        String title,
        String url,
        String thumbnailUrl,
        String description,
        LocalDateTime publishedAt
) {

    public static AdminRankingsLinkThumbnailResponse from(TrendRankingLink link) {
        return new AdminRankingsLinkThumbnailResponse(link.getId(), link.getTitle(), link.getUrl(),
                RankingLinkResponse.thumbnailUrl(link.getThumbnail()), link.getDescription(), link.getPublishedAt());
    }
}
