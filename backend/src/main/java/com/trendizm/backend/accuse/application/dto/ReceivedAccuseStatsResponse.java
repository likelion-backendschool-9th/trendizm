package com.trendizm.backend.accuse.application.dto;

/**
 * 관리자용. 한 회원이 받은 신고 요약. 전체 수는 목록(getReceivedAccuses)의 totalElements와 같아 따로 세지 않는다.
 * - open: 처리 대기 신고 건수
 * - actioned: 관리자가 숨기거나 삭제한 글 수(AccuseCloseAction.isActioned). 신고 건수가 아니라 글 수라,
 *   신고 30건이 달린 글을 한 번 숨기면 1이다. 기각, 단어 경고, 광고 표시, 확정 전 자동 숨김, 처리 결과를 남기기 전(close_action 칼럼이 생기기 전)에 닫은 신고는 넣지 않는다
 * - adMarked: 광고로 표시한 추천 아이템 수(뒷광고). 조치와 따로, 글 수로 센다
 */
public record ReceivedAccuseStatsResponse(long open, long actioned, long adMarked) {
}
