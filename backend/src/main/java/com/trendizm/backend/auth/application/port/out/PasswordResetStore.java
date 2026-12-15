package com.trendizm.backend.auth.application.port.out;

import com.trendizm.backend.auth.application.dto.PasswordResetEntry;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * 비밀번호 재설정 상태 저장소. 구현체는 adapter/out/redis/RedisPasswordResetStore.
 * 테스트에서는 메모리에 저장하는 구현을 쓴다(src/test/.../InMemoryPasswordResetStore).
 * 이메일은 표준 형태(앞뒤 공백 제거 + 소문자)로 넘긴다. 몇 번·몇 분 같은 규칙은 PasswordResetServiceImpl이 정한다.
 */
public interface PasswordResetStore {

    /** 재요청 대기 시간을 건다. 이미 걸려 있으면 false */
    boolean startCooldown(String email, Duration cooldown);

    /** 재요청 대기 시간을 푼다(IP별 하루 한도에 막혀 보내지 않았을 때) */
    void clearCooldown(String email);

    /** 이 이메일로 오늘 요청한 수를 1 올리고 올린 값을 돌려준다. 하루 뒤 0으로 돌아간다 */
    long incrementDailyRequests(String email);

    /** 토큰 해시를 저장한다. 아직 쓸 수 없고, 메일을 보낸 뒤 markLatest를 불러야 consume에서 받아들여진다 */
    void saveToken(String tokenHash, Long memberId, Instant issuedAt, Duration ttl);

    /**
     * 이 토큰을 회원의 최신 토큰으로 정하고, 토큰의 만료를 지금부터 ttl로 다시 건다(메일이 늦게 나가도 받은 때부터 ttl).
     * 앞의 토큰은 이제 consume에서 거절된다. 둘은 한 번에 일어난다.
     * 토큰이 이미 만료됐으면 아무것도 하지 않고 false(앞의 링크는 그대로 쓸 수 있다).
     * 메일을 보낸 뒤에 부른다. 먼저 부르면, 보내지 못한 링크 때문에 이미 받은 앞의 링크까지 쓸 수 없게 된다
     */
    boolean markLatest(Long memberId, String tokenHash, Duration ttl);

    /**
     * 토큰을 꺼내면서 지운다(한 번만 쓸 수 있다). 없거나 만료됐거나 이 회원의 최신 토큰이 아니면 빈 값.
     * 동시에 같은 토큰으로 두 번 불러도 하나만 값을 받는다
     */
    Optional<PasswordResetEntry> consume(String tokenHash);
}
