package com.trendizm.backend.auth.adapter.out.redis;

import com.trendizm.backend.auth.application.port.out.EmailVerificationStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 가입 전 이메일 인증 상태를 Redis에 둔다. 키에는 이메일 원문 대신 SHA-256을 쓴다(Redis 키 목록에 주소가 보이지 않게).
 * <pre>
 * email_verify:code:{h}      인증번호 해시 (10분)
 * email_verify:attempts:{h}  틀린 횟수 (번호와 같은 만료)
 * email_verify:cooldown:{h}  재발송 대기 (1분)
 * email_verify:daily:{h}     이 이메일의 오늘 발송 수 (첫 발송부터 하루)
 * email_verify:total:{날짜}   서버 전체 그날 발송 수 (이틀 뒤 만료)
 * email_verify:verified:{h}  확인을 마친 이메일 (30분)
 * </pre>
 */
@Component
@RequiredArgsConstructor
public class RedisEmailVerificationStore implements EmailVerificationStore {

    private static final String PREFIX = "email_verify:";
    private static final Duration DAY = Duration.ofDays(1);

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
        String attemptsKey = key("attempts", email);
        Long count = redisTemplate.opsForValue().increment(attemptsKey);
        if (count != null && count == 1) {
            Long ttlSeconds = redisTemplate.getExpire(key("code", email));
            Duration ttl = ttlSeconds != null && ttlSeconds > 0 ? Duration.ofSeconds(ttlSeconds) : Duration.ofMinutes(10);
            redisTemplate.expire(attemptsKey, ttl);
        }
        return count == null ? 0 : count;
    }

    @Override
    public void deleteCode(String email) {
        redisTemplate.delete(key("code", email));
        redisTemplate.delete(key("attempts", email));
    }

    @Override
    public void markVerified(String email, Duration ttl) {
        redisTemplate.opsForValue().set(key("verified", email), "1", ttl);
    }

    @Override
    public boolean isVerified(String email) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key("verified", email)));
    }

    @Override
    public void clearVerified(String email) {
        redisTemplate.delete(key("verified", email));
    }

    /** 처음 올릴 때만 만료를 건다. 이후 요청이 만료를 계속 늦추지 않게 한다 */
    private long incrementWithExpiry(String key, Duration ttl) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, ttl);
        }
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
