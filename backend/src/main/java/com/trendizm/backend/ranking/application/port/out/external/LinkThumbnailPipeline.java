package com.trendizm.backend.ranking.application.port.out.external;

import com.trendizm.backend.ranking.domain.enums.Platform;
import java.util.List;
import java.util.Map;

/**
 * 플랫폼의 썸네일 파이프라인(Platform.getSnapshotPipeline())을 실행해 게시물 주소마다 대표 이미지 주소를 찾는다.
 * 주소를 한 번에 모두 넘긴다(외부 실행 한 번으로 여러 게시물을 처리한다).
 * 구현체는 adapter/out/process/PythonLinkThumbnailPipeline(Python 파일 실행).
 * 이미지는 받지 않는다. 받기와 형식 확인은 ThumbnailImageDownloader가 한다.
 */
public interface LinkThumbnailPipeline {

    /**
     * 그 플랫폼의 파이프라인을 실행한다. 결과는 postUrls의 주소 → 이미지 주소이고, 찾지 못한 주소는 들어 있지 않다.
     * 파이프라인이 없는 플랫폼이면 IllegalArgumentException.
     * 실행이 실패하면(파일 없음, 실행 못 함, 종료 코드, 시간 초과, 결과 형식) 예외를 던진다.
     * 작업 스레드가 인터럽트되면 실행을 멈추고, 인터럽트 표시를 남긴 채 예외를 던진다.
     */
    Map<String, String> findImageUrls(Platform platform, List<String> postUrls);
}
