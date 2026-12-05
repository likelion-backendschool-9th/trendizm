package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.global.response.PageResponse;

/**
 * 관리자 회원 상세의 받은 신고. 요약(전체, 처리 대기, 조치된 신고 수)과 신고 목록 한 페이지(최신순).
 * 조치된 신고는 숨김·경고·삭제·광고 표시로 닫은 신고이고, 기각한 신고는 넣지 않는다
 */
public record AdminReceivedAccuses(
        long total,
        long open,
        long actioned,
        PageResponse<AdminReceivedAccuse> accuses
) {
}
