package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 관리자 피드 목록의 피드 하나(FeedAdminService). 숨긴 피드도 준다.
 * 다른 도메인(admin)이 받으므로 enum 대신 글자로 준다.
 * - platform: youtube, instagram, x, tiktok
 * - format: long, short
 * - hidden: 숨긴 피드(HIDDEN)면 true
 * - durationSeconds: 재생 길이(초). 모르면 null
 * - clusters: 연관도가 높은 순으로 최대 5개. 없으면 빈 목록
 * - thumbnailUrl: 화면의 img src에 그대로 쓰는 주소(/images/feeds/{파일명}). 없으면 null
 */
public record AdminFeedsResponse(
        Long id,
        String platform,
        String externalId,
        String format,
        String title,
        String profileName,
        String thumbnailUrl,
        String sourceUrl,
        Long viewCount,
        Integer durationSeconds,
        LocalDateTime publishedAt,
        boolean hidden,
        List<FeedAdminClusterResponse> clusters
) {

    /** 클러스터는 비운다. 목록을 만들 때 withClusters로 한 페이지를 한꺼번에 채운다 */
    public static AdminFeedsResponse from(Feed feed) {
        return new AdminFeedsResponse(
                feed.getId(),
                feed.getPlatform().name(),
                feed.getExternalId(),
                feed.getFormat().name().toLowerCase(Locale.ROOT),
                feed.getTitle(),
                feed.getProfileName(),
                FeedResponse.thumbnailUrl(feed.getThumbnail()),
                feed.getSourceUrl(),
                feed.getViewCount(),
                feed.getDurationSeconds(),
                feed.getPublishedAt(),
                feed.isHidden(),
                List.of()
        );
    }

    /** 이 피드의 클러스터. null이면 빈 목록 */
    public AdminFeedsResponse withClusters(List<FeedAdminClusterResponse> clusters) {
        return new AdminFeedsResponse(id, platform, externalId, format, title, profileName, thumbnailUrl, sourceUrl,
                viewCount, durationSeconds, publishedAt, hidden, clusters == null ? List.of() : List.copyOf(clusters));
    }

    /** 피드 수집 시작(POST /api/admin/feeds) 응답. 수집 상태(GET /api/admin/feeds/status의 status 이벤트)와 같은 값이다 */
    public record Collect(
            FeedCollectJobState state,
            Instant startedAt,
            Instant finishedAt,
            int linkCount,
            int unsupportedCount,
            int alreadyCollectedCount,
            int targetCount,
            List<AdminFeedsStatusResponse.PlatformCount> targetPlatforms,
            int readyCount,
            int analyzedCount,
            int pipelineErrorCount,
            List<AdminFeedsStatusResponse.ErrorReason> pipelineErrorReasons,
            String folder,
            int rowCount,
            int createdCount,
            int skippedCount,
            int failedCount,
            int clusterCreatedCount,
            int thumbnailMissingCount,
            String message,
            List<AdminFeedsStatusResponse.FailedRow> failed,
            List<AdminFeedsStatusResponse.StageTime> stages
    ) {

        public static Collect of(AdminFeedsStatusResponse value) {
            return new Collect(value.state(), value.startedAt(), value.finishedAt(), value.linkCount(),
                    value.unsupportedCount(), value.alreadyCollectedCount(), value.targetCount(),
                    value.targetPlatforms(), value.readyCount(), value.analyzedCount(), value.pipelineErrorCount(),
                    value.pipelineErrorReasons(), value.folder(), value.rowCount(), value.createdCount(),
                    value.skippedCount(), value.failedCount(), value.clusterCreatedCount(),
                    value.thumbnailMissingCount(), value.message(), value.failed(), value.stages());
        }
    }
}
