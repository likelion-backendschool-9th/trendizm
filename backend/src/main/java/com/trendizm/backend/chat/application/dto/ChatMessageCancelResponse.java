package com.trendizm.backend.chat.application.dto;

/** 답변 정지 결과. canceled가 false면 이미 저장하기 시작한 답변이라 멈추지 않고 끝까지 보낸다 */
public record ChatMessageCancelResponse(boolean canceled) {
}
