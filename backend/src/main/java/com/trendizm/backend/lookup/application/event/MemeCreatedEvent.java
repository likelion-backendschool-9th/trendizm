package com.trendizm.backend.lookup.application.event;

/** 밈 문서가 새로 만들어졌다. 커밋된 뒤 썸네일(MemeThumbnailServiceImpl)과 출처 게시판(MemeSourceSubforumServiceImpl)을 채운다 */
public record MemeCreatedEvent(Long memeId) {
}
