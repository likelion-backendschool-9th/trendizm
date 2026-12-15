package com.trendizm.backend.feed.application.dto;

import java.util.List;

/**
 * 피드 썸네일 폴더(/images/feeds)에 파일은 있는데 feeds.thumbnail에는 없는 파일. GET /api/admin/feeds/thumbnails/cleanup
 * fileCount는 폴더의 전체 파일 수, orphanCount와 files는 그런 파일의 수와 이름(이름 순)이다.
 */
public record FeedThumbnailOrphans(int fileCount, int orphanCount, List<String> files) {
}
