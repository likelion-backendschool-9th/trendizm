package com.trendizm.backend.member.application.dto;

/**
 * 다른 도메인에 넘기는 회원의 사용자화 정보 (MemberService.findProfiles, #142).
 * 값은 화면에 보이는 선택지 이름 그대로다. 예: ageGroup "20대 초반", gender "여성", mbti "INFP".
 * 답하지 않았거나 "선택 안 함"·"응답하지 않음"·"모름·선택 안 함"을 골랐으면 null이다.
 */
public record MemberProfileResponse(String ageGroup, String gender, String mbti) {

    public static final MemberProfileResponse EMPTY = new MemberProfileResponse(null, null, null);
}
