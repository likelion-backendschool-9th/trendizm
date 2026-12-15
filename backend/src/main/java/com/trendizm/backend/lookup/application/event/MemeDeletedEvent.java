package com.trendizm.backend.lookup.application.event;

/**
 * 만든 사람이 문서를 지웠다. 커밋된 뒤 썸네일 파일을 지운다(MemeThumbnailServiceImpl).
 * 임베딩은 MemeVisibilityChangedEvent로 지운다.
 *
 * @param thumbnail 지우기 전의 썸네일 파일명. 없었으면 null
 */
public record MemeDeletedEvent(Long memeId, String thumbnail) {
}
