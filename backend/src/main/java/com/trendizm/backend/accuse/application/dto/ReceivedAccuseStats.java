package com.trendizm.backend.accuse.application.dto;

/**
 * 관리자용. 한 회원이 받은 신고 수. 전체 수는 목록(getReceivedAccuses)의 totalElements와 같아 따로 세지 않는다.
 * - open: 처리 대기
 * - actioned: 관리자가 글을 숨기거나 삭제하며 닫은 신고(AccuseCloseAction.isActioned).
 *   기각, 단어 경고, 광고 표시, 처리 결과를 남기기 전(close_action 칼럼이 생기기 전)에 닫은 신고는 넣지 않는다
 * - adMarked: 추천 아이템을 광고로 표시하며 닫은 신고(뒷광고). 조치와 따로 센다
 */
public record ReceivedAccuseStats(long open, long actioned, long adMarked) {
}
