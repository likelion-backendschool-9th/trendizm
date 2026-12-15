package com.trendizm.backend.ranking.application.port.out.external;

import com.trendizm.backend.ranking.domain.enums.Platform;
import java.time.LocalDateTime;

/**
 * RankingLinkRepository.findRankedLinks의 결과. 화면에 나오는 순위 링크 하나.
 * platform·categorySlug·keyword·collectedAt은 그 링크가 달린 순위의 값이고, sortOrder는 순위 안 링크 순서(0부터)다.
 * thumbnail은 지금 저장된 값(저장한 썸네일 파일명, 예전에 넣은 이미지 주소, 또는 null)이다.
 */
public record RankedLink(
        Long linkId,
        Platform platform,
        String categorySlug,
        String keyword,
        LocalDateTime collectedAt,
        int sortOrder,
        String url,
        String thumbnail
) {
}
