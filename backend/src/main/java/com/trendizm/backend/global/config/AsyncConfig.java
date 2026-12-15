package com.trendizm.backend.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * @Async를 켠다. 실행기는 Spring Boot가 만드는 기본 applicationTaskExecutor를 쓴다.
 * 쓰는 곳: 검색·조회 활동 기록(activity ActivityServiceImpl), 밈 썸네일 파일 삭제(lookup MemeThumbnailServiceImpl.onMemeDeleted).
 * 외부 접속처럼 오래 걸리는 작업은 넣지 않는다. 밈 썸네일 받기는 lookup의 전용 실행기를 쓴다
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
