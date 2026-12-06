package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자 회원 상세의 받은 신고. 요약(전체, 처리 대기, 조치된, 광고 표시된 신고 수)과 신고 목록 한 페이지(최신순).
 * - actioned: 글을 숨기거나 삭제하며 닫은 신고. 기각, 단어 경고(같은 단어의 문서 전부에 걸리는 표시), 광고 표시는 넣지 않는다
 * - adMarked: 추천 아이템을 광고로 표시하며 닫은 신고(뒷광고). 조치와 따로 센다
 */
public record AdminReceivedAccuses(
        long total,
        long open,
        long actioned,
        long adMarked,
        PageResponse<AdminReceivedAccuse> accuses
) {
}
