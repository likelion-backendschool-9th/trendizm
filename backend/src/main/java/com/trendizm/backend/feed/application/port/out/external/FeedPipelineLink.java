package com.trendizm.backend.feed.application.port.out.external;

import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.time.LocalDateTime;

/**
 * 피드 수집 파이프라인에 넘기는 영상 하나. 순위 링크(ranking RankingLinkSourceResponse)에서 만든다.
 * - platform, externalId: 순위 링크 주소에서 꺼낸 플랫폼과 영상 ID(FeedSourceUrl)
 * - url: 순위 링크 주소 그대로. feed.csv의 source_url이 된다
 * - title, description, publishedAt: 순위 링크의 값(한국 시각). 없으면 null
 */
public record FeedPipelineLink(
        FeedPlatform platform,
        String externalId,
        String url,
        String title,
        String description,
        LocalDateTime publishedAt
) {
}
