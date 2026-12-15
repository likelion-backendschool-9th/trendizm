package com.trendizm.backend.auth.application.port.out.external;

import java.time.Duration;
import java.util.Optional;

/**
 * 가입 전 이메일 인증 상태 저장소. 구현체는 adapter/out/redis/RedisEmailVerificationStore.
 * 테스트에서는 메모리에 저장하는 구현을 쓴다(src/test/.../InMemoryEmailVerificationStore).
 * 이메일은 표준 형태(앞뒤 공백 제거 + 소문자)로 넘긴다. 몇 번·몇 분 같은 규칙은 EmailVerificationServiceImpl이 정한다.
 */
public interface EmailVerificationStore {

    /** 재발송 대기 시간을 건다. 이미 걸려 있으면 false (아직 다시 보낼 수 없음) */
    boolean startCooldown(String email, Duration cooldown);

    /** 메일을 보내지 못했을 때 바로 다시 요청할 수 있게 대기 시간을 푼다 */
    void clearCooldown(String email);

    /** 이 이메일로 오늘 보낸 수를 1 올리고 올린 값을 돌려준다. 하루 뒤 0으로 돌아간다 */
    long incrementDailySends(String email);

    /** 서버 전체에서 오늘(dateKey, 예: 2026-12-02) 보낸 수를 1 올리고 올린 값을 돌려준다 */
    long incrementGlobalDailySends(String dateKey);

    /** 메일을 보내지 못했을 때 올린 수를 되돌린다(이메일별·전체 모두) */
    void undoSendCounts(String email, String dateKey);

    /** 서버 전체 그날 발송 수만 1 되돌린다. 비밀번호 재설정 메일(PasswordResetServiceImpl)도 같은 전체 수를 쓴다 */
    void undoGlobalDailySend(String dateKey);

    /**
     * 이 IP에서 오늘(dateKey) 요청한 메일 수를 1 올리고 올린 값을 돌려준다. 가입 인증번호와 비밀번호 찾기 메일을 합쳐 센다.
     * ip는 그대로 넘기고 저장할 때 해시로 바꾼다(이메일과 같은 이유)
     */
    long incrementIpDailySends(String ip, String dateKey);

    /** 이 IP의 오늘 요청 수를 1 되돌린다. 0 밑으로는 내려가지 않는다 */
    void undoIpDailySend(String ip, String dateKey);

    /** 인증번호의 해시를 저장한다. 틀린 횟수는 0으로 돌아간다. 앞의 번호는 덮어쓴다 */
    void saveCode(String email, String codeHash, Duration ttl);

    Optional<String> findCodeHash(String email);

    /** 틀린 횟수를 1 올리고 올린 값을 돌려준다 */
    long incrementAttempts(String email);

    /** 인증번호와 틀린 횟수를 지운다 */
    void deleteCode(String email);

    /**
     * 확인을 마친 이메일로 표시한다. 확인한 브라우저에 준 가입 토큰의 해시를 함께 둔다. ttl 안에 가입해야 한다.
     * 다시 확인하면 앞의 토큰은 쓸 수 없다
     */
    void markVerified(String email, String tokenHash, Duration ttl);

    /** 확인을 마친 이메일이면 가입 토큰의 해시 */
    Optional<String> findVerifiedTokenHash(String email);

    /** 가입이 끝나면 표시를 지운다. 같은 인증으로 두 번 가입하지 못하게 한다 */
    void clearVerified(String email);
}
