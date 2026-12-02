package com.trendizm.backend.chat.application.dto;

/**
 * 오늘(한국 시간) 질문할 수 있는 횟수.
 *
 * @param limit 하루에 할 수 있는 질문 수
 * @param remaining 오늘 남은 질문 수
 */
public record ChatQuotaResult(int limit, int remaining) {
}
