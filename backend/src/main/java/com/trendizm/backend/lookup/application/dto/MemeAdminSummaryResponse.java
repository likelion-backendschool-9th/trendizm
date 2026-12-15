package com.trendizm.backend.lookup.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 밈 등록 관리의 문서 하나. 숨긴 문서도 준다.
 * - status: public, warned(단어 경고), hidden. warned도 사용자에게 보이는 문서다
 * - interpretationCount: 공개 의견 수. 숨긴 의견은 세지 않는다(사용자 화면의 수와 같다)
 * - thumbnail: 저장한 썸네일 파일명. 화면은 GET /api/lookup/memes/thumbnails/{thumbnail}로 불러온다. 없으면 null
 */
public record MemeAdminSummaryResponse(
        Long id,
        String word,
        String title,
        String sourceUrl,
        String thumbnail,
        String status,
        long interpretationCount,
        LocalDateTime createdAt
) {
}
