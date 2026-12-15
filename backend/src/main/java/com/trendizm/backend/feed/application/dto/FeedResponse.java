package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.time.LocalDateTime;

/**
 * 피드 하나. 임베드 주소는 저장하지 않으므로 화면이 platform과 externalId로 만든다.
 * 조회에는 공개(PUBLIC) 피드만 나오므로 status는 넣지 않는다.
 * thumbnailUrl은 화면의 img src에 그대로 쓰는 주소이고, 썸네일이 없으면 null이다.
 * thumbnail 칼럼이 저장한 파일명으로 /images/feeds/{파일명}을 만든다. 파일은 업로드 이미지 폴더의 feeds에 있고,
 * 로컬은 next dev가, 운영은 proxy(nginx)가 내보낸다(AGENTS.md "업로드 파일").
 */
public record FeedResponse(
        Long id,
        FeedPlatform platform,
        String externalId,
        FeedFormat format,
        String title,
        String profileName,
        String thumbnailUrl,
        String sourceUrl,
        Integer durationSeconds,
        Long viewCount,
        LocalDateTime publishedAt
) {

    /** 저장한 썸네일 파일의 주소 앞부분. 저장 폴더(LocalFeedThumbnailStorage.SUBDIRECTORY)와 맞춘다 */
    public static final String THUMBNAIL_PATH = "/images/feeds/";

    public static FeedResponse from(Feed feed) {
        return new FeedResponse(
                feed.getId(),
                feed.getPlatform(),
                feed.getExternalId(),
                feed.getFormat(),
                feed.getTitle(),
                feed.getProfileName(),
                thumbnailUrl(feed.getThumbnail()),
                feed.getSourceUrl(),
                feed.getDurationSeconds(),
                feed.getViewCount(),
                feed.getPublishedAt()
        );
    }

    /** 파일명은 숫자·영문·-·_·.만 써서(FeedThumbnailFilename) 주소에 그대로 넣는다 */
    static String thumbnailUrl(String thumbnail) {
        return thumbnail == null ? null : THUMBNAIL_PATH + thumbnail;
    }
}
