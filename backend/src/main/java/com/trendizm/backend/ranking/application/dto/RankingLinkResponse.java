package com.trendizm.backend.ranking.application.dto;

import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/**
 * 순위 키워드의 관련 링크. thumbnailUrl은 화면의 img src에 그대로 쓰는 주소이고, 썸네일이 없으면 null이다.
 * - thumbnail 칼럼이 저장한 파일명이면 /images/thumbs/{파일명}(한글·공백은 퍼센트 인코딩). 파일은 업로드 이미지 폴더의
 *   thumbs에 있고, 로컬은 next dev가, 운영은 proxy(nginx)가 내보낸다(AGENTS.md "업로드 파일")
 * - 예전에 넣은 이미지 주소(https://...)면 그대로 준다
 */
public record RankingLinkResponse(
        Long id,
        String title,
        String url,
        String thumbnailUrl,
        String description,
        LocalDateTime publishedAt
) {

    /** 저장한 썸네일 파일의 주소 앞부분. 저장 폴더(LocalRankingThumbnailStorage.SUBDIRECTORY)와 맞춘다 */
    public static final String THUMBNAIL_PATH = "/images/thumbs/";

    public static RankingLinkResponse from(TrendRankingLink link) {
        return new RankingLinkResponse(link.getId(), link.getTitle(), link.getUrl(), thumbnailUrl(link.getThumbnail()),
                link.getDescription(), link.getPublishedAt());
    }

    /** 파일명에는 / 가 들어가지 않고(RankingThumbnailFilename) 주소에는 항상 들어간다 */
    static String thumbnailUrl(String thumbnail) {
        if (thumbnail == null || thumbnail.isBlank()) {
            return null;
        }
        if (thumbnail.contains("/")) {
            return thumbnail;
        }
        // URLEncoder는 폼 형식이라 공백을 +로 바꾼다. 주소 경로에서는 %20이어야 한다(파일명의 +는 %2B로 바뀌어 섞이지 않는다)
        return THUMBNAIL_PATH + URLEncoder.encode(thumbnail, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
