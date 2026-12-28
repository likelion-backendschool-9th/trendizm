package com.trendizm.backend.feed.application.port.out.external;

import java.util.List;
import java.util.Optional;

/**
 * 피드 수집 파이프라인(python/feed/feed_pipeline.py)을 실행한다. 대상 영상을 한 번에 모두 넘기면 파이프라인이
 * 영상 정보를 모으고 Gemini로 영상을 분석해 결과 폴더(feeds_YYYYMMDD_HHmmSS)에 feed.csv와 썸네일을 남긴다.
 * 구현체는 adapter/out/process/PythonFeedPipeline(Python 파일 실행).
 */
public interface FeedPipeline {

    /**
     * 파이프라인을 실행하고, 끝나면 결과 폴더의 feed.csv를 읽어 준다. 몇 시간 걸릴 수 있다.
     * clusterNames는 이미 있는 클러스터 이름이고, Gemini가 같은 뜻의 요소에 그 이름을 그대로 쓰게 한다.
     * listener는 파이프라인이 로그나 진행 상황을 낼 때마다 불린다(다른 스레드에서 불릴 수 있다). 늦게 돌아오면 파이프라인이 멈춘다.
     * 실행이 실패하면(파일 없음, 키 없음, 실행 못 함, 종료 코드, 시간 초과, 결과 형식) IllegalStateException이다.
     * 작업 스레드가 인터럽트되면 실행을 멈추고, 인터럽트 표시를 남긴 채 예외를 던진다.
     */
    FeedPipelineResult collect(List<FeedPipelineLink> links, List<String> clusterNames, ProgressListener listener);

    /**
     * 결과 폴더의 썸네일 파일 내용. feed.csv의 thumbnail_file 값을 그대로 넘긴다.
     * 폴더나 파일 이름이 형식에 맞지 않거나, 파일이 없거나 너무 크면 empty
     */
    Optional<byte[]> readThumbnail(String folder, String filename);

    /** 진행 상황. 진행 수만 필요하면 람다로 넘길 수 있게 나머지는 기본 동작이 없는 default 메서드로 둔다 */
    @FunctionalInterface
    interface ProgressListener {

        /** 영상 하나를 처리했다. done은 처리를 마친 영상 수(실패 포함), total은 처리할 영상 수 */
        void onProgress(int done, int total);

        /** 영상 정보 모으기가 끝나고 분석을 시작한다. ready는 정보를 받아 분석할 영상 수 */
        default void onReady(int ready, int total) {
        }

        /** 영상 하나를 처리하지 못했다. reason은 파이프라인이 낸 문구 그대로다. 같은 줄이 onLog로도 온다 */
        default void onError(String reason) {
        }

        /** 로그 한 줄. 진행 수(onProgress·onReady)를 알리는 줄은 오지 않는다 */
        default void onLog(String line) {
        }
    }
}
