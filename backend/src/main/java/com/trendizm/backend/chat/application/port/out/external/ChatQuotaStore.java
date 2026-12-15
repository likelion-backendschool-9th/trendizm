package com.trendizm.backend.chat.application.port.out.external;

import java.time.Duration;
import java.time.LocalDate;

/** 회원별 하루 질문 수, 서버 전체 하루 답변 모델 호출 수와 "답변 만드는 중" 잠금. 구현체는 adapter/out/redis/RedisChatQuotaStore */
public interface ChatQuotaStore {

    /**
     * 이 회원의 답변 잠금을 잡는다. 이미 잡혀 있으면 false.
     * token은 잡은 쪽을 구별하는 값이고, 서버가 죽어 풀지 못해도 ttl이 지나면 저절로 풀린다
     */
    boolean acquire(Long userId, String token, Duration ttl);

    /** 잠금을 푼다. ttl이 지나 다른 요청이 새로 잡은 잠금이면(token이 다르면) 건드리지 않는다 */
    void release(Long userId, String token);

    /** 그날 질문 수를 하나 쓴다. 이미 limit만큼 썼으면 쓰지 않고 false */
    boolean use(Long userId, LocalDate day, int limit);

    /** 그날 쓴 질문 수. 없으면 0 */
    int used(Long userId, LocalDate day);

    /** 쓴 질문 수를 하나 돌려준다(우리 쪽이나 AI 오류로 답하지 못했을 때). 0 아래로는 내려가지 않는다 */
    void refund(Long userId, LocalDate day);

    /**
     * 서버 전체에서 그날 답변 모델(Flash Lite) 호출 수를 calls만큼 미리 쓴다.
     * 쓰고 나면 limit을 넘는 경우 하나도 쓰지 않고 false
     */
    boolean useGlobal(LocalDate day, int limit, int calls);

    /** 미리 썼지만 부르지 않은 호출 수를 돌려준다. 0 아래로는 내려가지 않는다 */
    void refundGlobal(LocalDate day, int calls);
}
