package com.trendizm.backend.admin.application.dto;

/**
 * 관리자가 출처에서 썸네일을 다시 받은 결과. meme은 목록과 같은 한 줄이라 화면이 그대로 바꿔 끼운다.
 * found가 false면 이미지를 찾지 못했고 기존 썸네일은 그대로다
 */
public record AdminMemeThumbnailRefreshResponse(boolean found, AdminMemeSummaryResponse meme) {
}
