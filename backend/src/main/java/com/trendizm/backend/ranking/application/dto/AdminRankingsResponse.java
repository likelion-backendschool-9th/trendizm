package com.trendizm.backend.ranking.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET·PUT /api/admin/rankings 응답. GET /api/rankings와 같은 모양이고, 미분류 카테고리와 10위 밖 순위도 준다.
 * 서비스가 RankingsResponse로 만든 뒤 of로 옮긴다.
 * 플랫폼·카테고리의 가장 최근 스냅샷 하나이고, rankings는 순위 순서다.
 * platform은 slug(예: youtube), categoryId는 GET /api/rankings/tabs의 카테고리 id다. 이름은 화면에서 그 목록과 맞춰 보여 준다.
 * startedAt은 집계 기간의 시작이고 없을 수 있다. 아직 수집한 스냅샷이 없으면 startedAt·collectedAt은 null, rankings는 빈 목록이다.
 */
public record AdminRankingsResponse(
        String platform,
        Long categoryId,
        LocalDateTime startedAt,
        LocalDateTime collectedAt,
        List<RankingResponse> rankings
) {

    public static AdminRankingsResponse of(RankingsResponse value) {
        return new AdminRankingsResponse(value.platform(), value.categoryId(), value.startedAt(),
                value.collectedAt(), value.rankings());
    }

    /**
     * 순위 CSV 업로드(POST /api/admin/rankings) 결과.
     * skipped는 저장하지 않은 줄(DB에 없는 카테고리, 순위가 빈 줄), merged는 같은 카테고리에서 하나로 합친 키워드다.
     */
    public record Import(
            LocalDateTime collectedAt,
            int savedRankingCount,
            int savedLinkCount,
            List<SkippedRow> skipped,
            List<MergedKeyword> merged
    ) {

        /** 저장하지 않은 줄과 그 이유 */
        public record SkippedRow(int line, String category, String keyword, String reason) {
        }

        /**
         * 대소문자만 다르거나 완전히 같아서 하나로 합친 키워드. keyword는 저장한 형태이고,
         * lines는 합친 줄 번호이며 처음 줄이 남긴 줄이다(순위가 높은 줄, 순위가 같으면 위쪽 줄).
         */
        public record MergedKeyword(String category, String keyword, List<Integer> lines) {
        }
    }
}
