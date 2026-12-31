package com.trendizm.backend.lookup.application.port.out.external;

import java.time.Duration;

/**
 * 같은 단어·출처로 문서를 만드는 요청을 한 번에 하나씩 처리하게 하는 잠금(서버가 여러 대여도 함께 쓴다).
 * DB에 중복을 막는 제약이 없어서, 잠금 없이 두 요청이 동시에 "없음"을 확인하면 같은 문서가 두 개 생긴다.
 * 구현체는 adapter/out/redis/RedisMemeSourceLock.
 */
public interface MemeSourceLock {

    /** 잠금이 비어 있으면 token으로 잡고 true. 다른 요청이 잡고 있으면 false. ttl이 지나면 저절로 풀린다(서버가 죽어도 남지 않게) */
    boolean acquire(String key, String token, Duration ttl);

    /** 내 token으로 잡은 잠금만 푼다. 만료된 뒤 다른 요청이 잡은 잠금은 그대로 둔다 */
    void release(String key, String token);
}
