package com.trendizm.backend.member.application.dto;

/** 관리자 회원 관리의 회원 수. 탈퇴한 회원은 세지 않는다. total은 active와 suspended의 합 */
public record AdminMembersStatsResponse(long total, long active, long suspended) {
}
