package com.trendizm.backend.mypage.application.dto;

/**
 * 마이페이지 첫 화면의 활동 요약(#189).
 * - pointBalance: 보유 포인트
 * - commentCount: 작성한 댓글 수 = 밈 댓글 + 아이템 댓글(대댓글 포함, 삭제한 댓글 제외). 관리자 회원 목록의 "댓글" 수와 같은 기준(사용자용 조회로 따로 센다)
 */
public record MypageResponse(int pointBalance, long commentCount) {
}
