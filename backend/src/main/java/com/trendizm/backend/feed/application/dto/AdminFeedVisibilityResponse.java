package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Feed;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * PUT /api/admin/feeds/{feedId}/visibility 응답. 관리자 피드 목록(GET /api/admin/feeds)의 한 줄과 같은 모양이다.
 * 관리자 피드 목록의 피드 하나(FeedAdminService). 숨긴 피드도 준다.
 * 다른 도메인(admin)이 받으므로 enum 대신 글자로 준다.
 * - platform: youtube, instagram, x, tiktok
 * - format: long, short
 * - hidden: 숨긴 피드(HIDDEN)면 true
 * - durationSeconds: 재생 길이(초). 모르면 null
 * - clusters: 연관도가 높은 순으로 최대 5개. 없으면 빈 목록
 * - thumbnailUrl: 화면의 img src에 그대로 쓰는 주소(/images/feeds/{파일명}). 없으면 null
 */
public record AdminFeedVisibilityResponse(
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
    public static AdminFeedVisibilityResponse from(Feed feed) {
        return new AdminFeedVisibilityResponse(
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
    public AdminFeedVisibilityResponse withClusters(List<FeedAdminClusterResponse> clusters) {
        return new AdminFeedVisibilityResponse(id, platform, externalId, format, title, profileName, thumbnailUrl,
                sourceUrl, viewCount, durationSeconds, publishedAt, hidden,
                clusters == null ? List.of() : List.copyOf(clusters));
    }
}
