package com.trendizm.backend.member.application.port.out;

/** 회원 한 명이 질문 하나에 고른 선택지 이름 (MemberFurtherAnswerRepository.findAnswerLabels) */
public record FurtherAnswerRow(Long userId, String questionCode, String label) {
}
