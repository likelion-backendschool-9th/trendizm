package com.trendizm.backend.member.application.dto;

/**
 * 회원들이 고른 사용자화 정보 값 하나와 그 값을 고른 회원 수 (MemberService.countProfileValues).
 * attribute는 항목 이름(예: ageGroup, hobbies), value는 선택지 이름 그대로(예: "20대 초반")다.
 */
public record MemberProfileValueCountResponse(String attribute, String value, long count) {
}
