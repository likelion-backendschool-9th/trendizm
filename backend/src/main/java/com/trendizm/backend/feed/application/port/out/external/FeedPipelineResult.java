package com.trendizm.backend.feed.application.port.out.external;

import java.util.List;

/**
 * 피드 수집 파이프라인의 결과.
 * - folder: 결과 폴더 이름(feeds_YYYYMMDD_HHmmSS, 한국 시각). Python 폴더의 cache 아래에 있다
 * - rows: feed.csv의 줄(헤더 제외, 파일 순서)
 * - errorCount: 파이프라인이 처리하지 못한 영상 수(비공개·삭제·사진 게시물·받기 실패·분석 실패 등). 이유는 결과 폴더의 errors.json
 */
public record FeedPipelineResult(String folder, List<FeedPipelineRow> rows, int errorCount) {
}
