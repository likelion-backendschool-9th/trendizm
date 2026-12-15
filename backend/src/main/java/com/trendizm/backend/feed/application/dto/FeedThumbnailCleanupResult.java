package com.trendizm.backend.feed.application.dto;

import java.util.List;

/**
 * 피드 썸네일 정리 결과. POST /api/admin/feeds/thumbnails/cleanup
 * fileCount는 정리 전 폴더의 전체 파일 수, deleted는 지운 파일, failed는 지우지 못한 파일(이름 순)이다.
 */
public record FeedThumbnailCleanupResult(int fileCount, int deletedCount, List<String> deleted, List<String> failed) {
}
