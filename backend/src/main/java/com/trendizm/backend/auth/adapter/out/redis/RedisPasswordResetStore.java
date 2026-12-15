package com.trendizm.backend.auth.adapter.out.redis;

import com.trendizm.backend.auth.application.port.out.external.PasswordResetEntry;
import com.trendizm.backend.auth.application.port.out.external.PasswordResetStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * 비밀번호 재설정 상태를 Redis에 둔다. 이메일 키에는 원문 대신 SHA-256을 쓴다(키 목록에 주소가 보이지 않게).
 * <pre>
 * password_reset:cooldown:{h}     재요청 대기 (1분)
 * password_reset:daily:{h}        이 이메일의 오늘 요청 수 (첫 요청부터 하루)
 * password_reset:token:{토큰 해시} "회원 id:만든 시각(ISO-8601, 나노초까지)" (30분. 메일을 보내면 그때부터 다시 30분)
 * password_reset:member:{회원 id}  이 회원의 최신 토큰 해시 (메일을 보낸 뒤부터 30분). 새 링크를 보내면 덮어써서 앞의 링크를 막는다
 * 만든 시각은 밀리초로 줄이지 않는다. 회원의 비밀번호 변경 시각(마이크로초)과 비교하는데, 줄이면 같은 밀리초 안의 순서가 뒤집힌다
 * </pre>
 * 하루 요청 수는 RedisEmailVerificationStore.INCREMENT 스크립트로 올린다(INCR과 만료를 한 번에).
 */
@Component
@RequiredArgsConstructor
public class RedisPasswordResetStore implements PasswordResetStore {

    private static final String PREFIX = "password_reset:";
    private static final Duration DAY = Duration.ofDays(1);

    /**
     * 토큰(KEYS[1])을 꺼내면서 지운다. 회원의 최신 토큰(KEYS[2]의 값)이 이 토큰(ARGV[1])일 때만 값을 돌려주고 최신 표시도 지운다.
     * 스크립트 하나로 실행되므로, 같은 토큰으로 동시에 불러도 하나만 값을 받는다.
     * 회원 키는 토큰 값을 먼저 읽어 알아낸 뒤 KEYS로 넘긴다(스크립트가 쓰는 키는 모두 KEYS로 받는다)
     */
    static final RedisScript<String> CONSUME = new DefaultRedisScript<>("""
            local value = redis.call('GET', KEYS[1])
            if not value then
              return false
            end
            redis.call('DEL', KEYS[1])
            if redis.call('GET', KEYS[2]) ~= ARGV[1] then
              return false
            end
            redis.call('DEL', KEYS[2])
            return value
            """, String.class);

    /**
     * 토큰(KEYS[1])의 만료를 지금부터 ARGV[1]밀리초로 다시 걸고, 걸렸을 때만 회원의 최신 토큰(KEYS[2])으로 정한다.
     * 토큰이 이미 만료됐으면(메일이 30분 넘게 밀림) 최신으로 정하지 않는다. 정하면 아직 쓸 수 있는 앞의 링크까지 막힌다.
     * 스크립트 하나라 만료 다시 걸기와 최신 표시가 한쪽만 되는 일이 없다
     */
    static final RedisScript<Boolean> MARK_LATEST = new DefaultRedisScript<>("""
            if redis.call('PEXPIRE', KEYS[1], ARGV[1]) == 1 then
              redis.call('SET', KEYS[2], ARGV[2], 'PX', ARGV[1])
              return 1
            end
            return 0
            """, Boolean.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean startCooldown(String email, Duration cooldown) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key("cooldown", email), "1", cooldown));
    }

    @Override
    public void clearCooldown(String email) {
        redisTemplate.delete(key("cooldown", email));
    }

    @Override
    public long incrementDailyRequests(String email) {
        Long count = redisTemplate.execute(RedisEmailVerificationStore.INCREMENT,
                List.of(key("daily", email)), String.valueOf(DAY.toMillis()));
        return count == null ? 0 : count;
    }

    @Override
    public void saveToken(String tokenHash, Long memberId, Instant issuedAt, Duration ttl) {
        redisTemplate.opsForValue().set(PREFIX + "token:" + tokenHash, memberId + ":" + issuedAt, ttl);
    }

    @Override
    public boolean markLatest(Long memberId, String tokenHash, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.execute(MARK_LATEST,
                List.of(PREFIX + "token:" + tokenHash, PREFIX + "member:" + memberId),
                String.valueOf(ttl.toMillis()), tokenHash));
    }

    @Override
    public Optional<PasswordResetEntry> consume(String tokenHash) {
        String tokenKey = PREFIX + "token:" + tokenHash;
        String saved = redisTemplate.opsForValue().get(tokenKey);
        if (saved == null) {
            return Optional.empty();
        }
        PasswordResetEntry entry = parse(saved);
        String value = redisTemplate.execute(CONSUME,
                List.of(tokenKey, PREFIX + "member:" + entry.memberId()), tokenHash);
        return value == null ? Optional.empty() : Optional.of(parse(value));
    }

    static PasswordResetEntry parse(String value) {
        int colon = value.indexOf(':');
        return new PasswordResetEntry(Long.valueOf(value.substring(0, colon)), Instant.parse(value.substring(colon + 1)));
    }

    private static String key(String kind, String email) {
        return PREFIX + kind + ":" + sha256Hex(email);
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }
}
