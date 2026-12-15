package com.trendizm.backend.lookup.application.dto;

/**
 * 관리자가 출처에서 썸네일을 다시 받은 결과.
 * found가 false면 이미지를 찾지 못했고, 문서에 저장돼 있던 썸네일 파일은 바꾸지 않았다.
 */
public record MemeThumbnailRefreshResponse(boolean found, MemeAdminSummaryResponse meme) {
}
