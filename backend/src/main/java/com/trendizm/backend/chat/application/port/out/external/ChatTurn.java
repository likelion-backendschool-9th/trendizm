package com.trendizm.backend.chat.application.port.out.external;

/** 프롬프트에 넣는 이전 메시지 하나. role은 "user" 또는 "assistant" */
public record ChatTurn(String role, String content) {
}
