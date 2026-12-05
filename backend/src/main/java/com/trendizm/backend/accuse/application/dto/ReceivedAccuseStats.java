package com.trendizm.backend.accuse.application.dto;

/**
 * 관리자용. 한 회원이 받은 신고 수. 전체 수는 목록(getReceivedAccuses)의 totalElements와 같아 따로 세지 않는다.
 * - open: 처리 대기
 * - actioned: 관리자가 글에 조치(숨김·경고·삭제·광고 표시)하며 닫은 신고. 기각했거나 처리 결과를 남기기 전(close_action 칼럼이 생기기 전)에 닫은 신고는 넣지 않는다
 */
public record ReceivedAccuseStats(long open, long actioned) {
}
