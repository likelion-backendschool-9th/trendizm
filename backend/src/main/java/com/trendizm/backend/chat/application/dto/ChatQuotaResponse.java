package com.trendizm.backend.chat.application.dto;

/**
 * 오늘(한국 시간) 질문할 수 있는 횟수.
 *
 * @param enabled AI를 쓸 수 있는지. false면 남은 횟수가 있어도 질문할 수 없다(CHAT_DISABLED)
 * @param limit 하루에 할 수 있는 질문 수
 * @param remaining 오늘 남은 질문 수
 */
public record ChatQuotaResponse(boolean enabled, int limit, int remaining) {
}
