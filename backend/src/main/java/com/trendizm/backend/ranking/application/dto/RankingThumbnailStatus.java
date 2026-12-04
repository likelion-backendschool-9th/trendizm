package com.trendizm.backend.ranking.application.dto;

import com.trendizm.backend.ranking.domain.enums.ThumbnailRefreshState;
import java.time.Instant;
import java.util.List;

/**
 * 순위 링크 썸네일 갱신 작업의 상태 (POST·GET /api/admin/rankings/snapshots-ranked).
 * 작업은 플랫폼마다 따로 돌아서 상태도 플랫폼마다 하나다.
 * - platform: 그 상태의 플랫폼 slug(예: instagram)
 * - targetCount: 그 플랫폼의 화면에 나오는 링크(카테고리별 최신 스냅샷 1~10위) 수
 * - processedCount: 지금까지 처리한 링크 수. updatedCount(새 썸네일 파일 저장) + skippedCount(이미 파일이 있어 건너뜀)
 *   + failedCount(찾지 못함)와 같다
 * - message: RUNNING이면 파이프라인을 실행하는 동안의 단계(예: "Instagram 게시물 303건의 이미지 주소를 찾는 중입니다"),
 *   STOPPED·FAILED면 멈춘 이유, COMPLETED면 실패한 파이프라인(그 플랫폼의 링크는 failed에 있다). 없으면 null
 * failed는 썸네일을 찾지 못한 링크이고, 이 링크들의 썸네일은 바꾸지 않았다.
 * 엔티티 하나로 만드는 응답이 아니라서 XxxResponse.from(entity) 규칙(ArchitectureTest) 대상이 아니도록 이름을 Response로 끝내지 않는다.
 */
public record RankingThumbnailStatus(
        ThumbnailRefreshState state,
        String platform,
        Instant startedAt,
        Instant finishedAt,
        int targetCount,
        int processedCount,
        int updatedCount,
        int skippedCount,
        int failedCount,
        String message,
        List<FailedLink> failed
) {

    /** 서버를 켠 뒤 그 플랫폼을 아직 실행하지 않은 상태. platform은 slug다 */
    public static RankingThumbnailStatus idle(String platform) {
        return new RankingThumbnailStatus(ThumbnailRefreshState.IDLE, platform, null, null, 0, 0, 0, 0, 0, null, List.of());
    }

    /** 썸네일을 찾지 못한 링크. platform은 slug다(예: instagram) */
    public record FailedLink(Long linkId, String platform, String url) {
    }
}
