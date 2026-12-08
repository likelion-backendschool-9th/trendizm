package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Feed;
import java.time.LocalDateTime;

/**
 * 관리자 피드 목록의 피드 하나(FeedAdminService). 숨긴 피드도 준다.
 * 다른 도메인(admin)이 받으므로 enum 대신 글자로 준다. 값은 FeedResponse와 같다.
 * - platform: youtube, instagram, x, tiktok
 * - format: LONG, SHORT
 * - hidden: 숨긴 피드(HIDDEN)면 true
 * - thumbnailUrl: 화면의 img src에 그대로 쓰는 주소(/images/feeds/{파일명}). 없으면 null
 */
public record FeedAdminSummary(
        Long id,
        String platform,
        String externalId,
        String format,
        String title,
        String profileName,
        String thumbnailUrl,
        String sourceUrl,
        Long viewCount,
        LocalDateTime publishedAt,
        boolean hidden
) {

    public static FeedAdminSummary from(Feed feed) {
        return new FeedAdminSummary(
                feed.getId(),
                feed.getPlatform().name(),
                feed.getExternalId(),
                feed.getFormat().name(),
                feed.getTitle(),
                feed.getProfileName(),
                FeedResponse.thumbnailUrl(feed.getThumbnail()),
                feed.getSourceUrl(),
                feed.getViewCount(),
                feed.getPublishedAt(),
                feed.isHidden()
        );
    }
}
