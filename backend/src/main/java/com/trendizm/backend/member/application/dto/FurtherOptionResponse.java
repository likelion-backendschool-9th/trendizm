package com.trendizm.backend.member.application.dto;

/** 사용자화 정보 질문의 선택지 하나. 저장할 때는 id를 보낸다 */
public record FurtherOptionResponse(Long id, String label) {
}
