package com.trendizm.backend.feed.application.port.out.external;

import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 피드 수집의 로그와 상태를 연결된 관리자 화면에 실시간으로 보내기. 구현체는 adapter/out/sse/SseFeedCollectPusher.
 * 마지막 수집의 로그와 상태를 들고 있다가, 새로 연결한 화면에는 처음부터 보낸다.
 * start·pushStatus·pushLog는 수집 작업이 부르므로 화면으로 보내기를 기다리지 않는다. 느린 화면이 수집을 늦추면 안 된다.
 */
public interface FeedCollectPusher {

    /** 새 수집이 시작됐다. 이전 수집의 로그를 비운다. 첫 상태는 바로 이어서 pushStatus로 넘긴다 */
    void start();

    /** 상태가 바뀌었다. 끝난 상태(state.isActive()가 false)를 넘기면 화면에 보낸 뒤 연결을 닫는다 */
    void pushStatus(AdminFeedsStatusResponse status);

    /** 파이프라인이 로그 한 줄을 냈다 */
    void pushLog(AdminFeedsStatusResponse.LogLine line);

    /** 새 연결을 연다. 지금까지의 로그와 상태를 먼저 보낸다. 수집 중이 아니면 그것만 보내고 닫는다 */
    SseEmitter subscribe();
}
