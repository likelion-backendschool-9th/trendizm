package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자 회원 상세의 받은 신고. 요약과 신고 목록 한 페이지(최신순). 요약은 단위가 둘이다.
 * - total, open: 신고 건수(목록의 신고 한 건씩과 맞는다)
 * - actioned: 숨기거나 삭제한 글 수. 신고 30건이 달린 글을 한 번 숨기면 1이다.
 *   기각, 단어 경고(같은 단어의 문서 전부에 걸리는 표시), 광고 표시는 넣지 않는다
 * - adMarked: 광고로 표시한 추천 아이템 수(뒷광고). 조치와 따로, 글 수로 센다
 */
public record AdminMemberAccusesResponse(
        long total,
        long open,
        long actioned,
        long adMarked,
        PageResponse<AdminReceivedAccuseResponse> accuses
) {
}
