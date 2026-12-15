package com.trendizm.backend.chat.application.port.out.external;

import java.time.Duration;

/**
 * 답변 하나를 취소할지 저장할지 정하는 곳. 구현체는 adapter/out/redis/RedisChatCancelStore.
 * 둘 중 먼저 부른 쪽만 이긴다. 그래서 "멈췄다"고 알린 답변이 저장되거나, 저장한 답변을 멈췄다고 알리는 일이 없다.
 * requestId는 화면이 질문마다 새로 만든 값이다. 회원별로 따로 본다
 */
public interface ChatCancelStore {

    /** 이 질문의 답변을 취소한다. 이미 저장하기 시작했으면 false. 질문보다 먼저 와도 된다. ttl이 지나면 기록을 지운다 */
    boolean cancel(Long userId, String requestId, Duration ttl);

    /** 이 질문의 답변이 취소됐는지. 저장할지는 이 값이 아니라 startSaving으로 정한다 */
    boolean isCanceled(Long userId, String requestId);

    /** 이 질문의 답변을 저장하기 시작한다. 먼저 취소됐으면 false */
    boolean startSaving(Long userId, String requestId, Duration ttl);
}
