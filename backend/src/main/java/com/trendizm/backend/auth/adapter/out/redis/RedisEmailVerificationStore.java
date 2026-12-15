package com.trendizm.backend.auth.adapter.out.redis;

import com.trendizm.backend.auth.application.port.out.external.EmailVerificationStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * 가입 전 이메일 인증 상태를 Redis에 둔다. 키에는 이메일 원문 대신 SHA-256을 쓴다(Redis 키 목록에 주소가 보이지 않게).
 * <pre>
 * email_verify:code:{h}      인증번호 해시 (10분)
 * email_verify:attempts:{h}  틀린 횟수 (번호와 같은 만료)
 * email_verify:cooldown:{h}  재발송 대기 (1분)
 * email_verify:daily:{h}     이 이메일의 오늘 발송 수 (첫 발송부터 하루)
 * email_verify:total:{날짜}   서버 전체 그날 발송 수 (이틀 뒤 만료)
 * email_verify:ip:{날짜}:{h}  이 IP의 그날 메일 요청 수. 가입 인증번호·비밀번호 찾기를 합쳐 센다 (이틀 뒤 만료)
 * email_verify:verified:{h}  확인을 마친 이메일. 값은 가입 토큰의 해시 (30분)
 * </pre>
 * 횟수를 올리고 만료를 거는 일은 Lua 스크립트 하나로 한다. INCR과 EXPIRE를 따로 보내면 그 사이에 연결이 끊길 때
 * 만료 없는 키가 남아, 그 이메일은 하루 한도에 영원히 걸린다(Redis는 스크립트 하나를 끊지 않고 실행한다).
 */
@Component
@RequiredArgsConstructor
public class RedisEmailVerificationStore implements EmailVerificationStore {

    private static final String PREFIX = "email_verify:";
    private static final Duration DAY = Duration.ofDays(1);

    /**
     * 하나 올리고 새 값을 준다. 처음 만든 키이거나 만료가 없으면 ARGV[1](밀리초) 뒤 만료를 건다.
     * 이미 만료가 있으면 그대로 둬서, 요청이 이어져도 만료가 늦춰지지 않는다
     */
    static final RedisScript<Long> INCREMENT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 or redis.call('PTTL', KEYS[1]) == -1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    /**
     * 틀린 횟수를 하나 올린다. 만료는 인증번호(KEYS[2])의 남은 시간에 맞춘다.
     * 번호가 그사이 만료됐으면 ARGV[1](밀리초)을 쓴다
     */
    static final RedisScript<Long> INCREMENT_ATTEMPTS = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 or redis.call('PTTL', KEYS[1]) == -1 then
              local ttl = redis.call('PTTL', KEYS[2])
              if ttl <= 0 then
                ttl = tonumber(ARGV[1])
              end
              redis.call('PEXPIRE', KEYS[1], ttl)
            end
            return count
            """, Long.class);

    /** 0보다 클 때만 하나 줄인다. 키가 없으면 만들지 않는다. DECR은 만료 시간을 바꾸지 않는다 */
    static final RedisScript<Long> DECREMENT_IF_POSITIVE = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') > 0 then
              return redis.call('DECR', KEYS[1])
            end
            return 0
            """, Long.class);

    /** 번호의 남은 시간을 읽지 못했을 때 틀린 횟수에 거는 만료 (번호 유효 시간과 같다) */
    private static final Duration ATTEMPTS_FALLBACK_TTL = Duration.ofMinutes(10);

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
    public long incrementDailySends(String email) {
        return incrementWithExpiry(key("daily", email), DAY);
    }

    @Override
    public long incrementGlobalDailySends(String dateKey) {
        return incrementWithExpiry(PREFIX + "total:" + dateKey, DAY.multipliedBy(2));
    }

    /** 0 밑으로 내려가지 않게, 1 이상일 때만 줄인다. 만료는 처음 올릴 때 건 그대로 둔다 */
    @Override
    public void undoSendCounts(String email, String dateKey) {
        decrementIfPositive(key("daily", email));
        decrementIfPositive(PREFIX + "total:" + dateKey);
    }

    @Override
    public void undoGlobalDailySend(String dateKey) {
        decrementIfPositive(PREFIX + "total:" + dateKey);
    }

    @Override
    public long incrementIpDailySends(String ip, String dateKey) {
        return incrementWithExpiry(ipKey(ip, dateKey), DAY.multipliedBy(2));
    }

    @Override
    public void undoIpDailySend(String ip, String dateKey) {
        decrementIfPositive(ipKey(ip, dateKey));
    }

    /** IP 원문 대신 해시를 쓴다. 날짜를 앞에 둬서 그날이 지나면 새로 센다 */
    private static String ipKey(String ip, String dateKey) {
        return PREFIX + "ip:" + dateKey + ":" + sha256Hex(ip);
    }

    @Override
    public void saveCode(String email, String codeHash, Duration ttl) {
        redisTemplate.opsForValue().set(key("code", email), codeHash, ttl);
        redisTemplate.delete(key("attempts", email));
    }

    @Override
    public Optional<String> findCodeHash(String email) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key("code", email)));
    }

    /** 틀린 횟수는 번호가 만료될 때 같이 사라지도록 번호의 남은 시간을 그대로 건다 */
    @Override
    public long incrementAttempts(String email) {
        Long count = redisTemplate.execute(INCREMENT_ATTEMPTS,
                List.of(key("attempts", email), key("code", email)),
                String.valueOf(ATTEMPTS_FALLBACK_TTL.toMillis()));
        return count == null ? 0 : count;
    }

    @Override
    public void deleteCode(String email) {
        redisTemplate.delete(key("code", email));
        redisTemplate.delete(key("attempts", email));
    }

    @Override
    public void markVerified(String email, String tokenHash, Duration ttl) {
        redisTemplate.opsForValue().set(key("verified", email), tokenHash, ttl);
    }

    @Override
    public Optional<String> findVerifiedTokenHash(String email) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key("verified", email)));
    }

    @Override
    public void clearVerified(String email) {
        redisTemplate.delete(key("verified", email));
    }

    private void decrementIfPositive(String key) {
        redisTemplate.execute(DECREMENT_IF_POSITIVE, List.of(key));
    }

    private long incrementWithExpiry(String key, Duration ttl) {
        Long count = redisTemplate.execute(INCREMENT, List.of(key), String.valueOf(ttl.toMillis()));
        return count == null ? 0 : count;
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
