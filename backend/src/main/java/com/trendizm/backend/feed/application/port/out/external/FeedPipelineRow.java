package com.trendizm.backend.feed.application.port.out.external;

import java.util.List;

/**
 * feed.csv 한 줄. 값은 파일에 적힌 문자열 그대로이고, 검사와 변환은 서비스가 한다.
 * - line: 파일에서 그 줄이 시작하는 줄 번호(1부터, 헤더 포함)
 * - format: SHORT 또는 LONG
 * - thumbnailFile: 결과 폴더 thumbnails/ 안의 파일 이름. 없으면 빈 문자열
 * - durationSeconds, viewCount: 정수. 모르면 빈 문자열
 * - clusters: JSON 배열 칸([{"name": 문자열, "relevance": 정수}, ...])을 읽은 목록. 형식이 다르면 null
 * - publishedAt: 한국 시각 ISO 형식(예: 2026-12-06T15:30:00). 모르면 빈 문자열
 * - error: 열 개수가 헤더와 다르면 그 이유. 이때 다른 값은 비어 있다. 문제가 없으면 null
 */
public record FeedPipelineRow(
        int line,
        String platform,
        String externalId,
        String format,
        String title,
        String profileName,
        String thumbnailFile,
        String sourceUrl,
        String durationSeconds,
        List<FeedPipelineCluster> clusters,
        String viewCount,
        String publishedAt,
        String error
) {
}
