package com.trendizm.backend.feed.adapter.out.redis;

import com.trendizm.backend.feed.application.port.out.external.CachedFeedClick;
import com.trendizm.backend.feed.application.port.out.external.FeedClickCache;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Redis에 저장한다. 시각은 밀리초(Unix)다.
 * - feed:click:active → 정렬 집합. 회원 id, 점수는 그 회원의 마지막 클릭 시각. 오래 누르지 않은 회원(떠남)을 찾는다
 * - feed:click:count:{회원 id} → 해시. 피드 id → 누른 횟수
 * - feed:click:last:{회원 id} → 정렬 집합. 피드 id, 점수는 그 피드를 마지막으로 누른 시각
 * - feed:click:debounce:{회원 id}:{피드 id} → 같은 피드를 짧은 시간에 다시 누른 것을 세지 않으려고 잠깐(debounce) 둔다
 * 확인과 변경을 한 번에 해야 해서 Lua 스크립트로 한다(Redis가 스크립트 하나를 끊지 않고 실행한다).
 * 회원별 키는 KEY_TTL 뒤 저절로 지워진다. 반영하면 바로 지우므로, 스케줄러가 오래 멈췄을 때만 쓰인다.
 * Redis가 응답하지 않으면 예외를 던지지 않는다. 클릭은 버리고, 조회는 빈 목록이다(RedisItemViewStore와 같다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisFeedClickCache implements FeedClickCache {

    static final String ACTIVE_KEY = "feed:click:active";
    static final Duration KEY_TTL = Duration.ofDays(7);

    /**
     * KEYS: debounce, count, last, active / ARGV: 피드 id, 회원 id, 시각, debounce(ms), 최대 피드 수, TTL(초).
     * debounce 키를 새로 만들었을 때만 세고 1, 이미 있으면(짧은 시간에 다시 누름) 0
     */
    static final RedisScript<Long> RECORD = new DefaultRedisScript<>("""
            if not redis.call('SET', KEYS[1], '1', 'NX', 'PX', ARGV[4]) then
              return 0
            end
            redis.call('HINCRBY', KEYS[2], ARGV[1], 1)
            redis.call('ZADD', KEYS[3], ARGV[3], ARGV[1])
            local overflow = redis.call('ZCARD', KEYS[3]) - tonumber(ARGV[5])
            if overflow > 0 then
              local oldest = redis.call('ZRANGE', KEYS[3], 0, overflow - 1)
              redis.call('ZREM', KEYS[3], unpack(oldest))
              redis.call('HDEL', KEYS[2], unpack(oldest))
            end
            redis.call('EXPIRE', KEYS[2], ARGV[6])
            redis.call('EXPIRE', KEYS[3], ARGV[6])
            redis.call('ZADD', KEYS[4], ARGV[3], ARGV[2])
            return 1
            """, Long.class);

    /**
     * KEYS: count, last, active / ARGV: 회원 id, idleBefore(ms, 빈 글자면 확인하지 않음).
     * [피드 id, 횟수, 마지막 시각, ...]을 주고 회원의 키를 지운다. idleBefore 뒤에 누른 회원이면 아무것도 하지 않고 빈 목록
     */
    @SuppressWarnings("rawtypes")
    static final RedisScript<List> TAKE = new DefaultRedisScript<>("""
            if ARGV[2] ~= '' then
              local score = redis.call('ZSCORE', KEYS[3], ARGV[1])
              if score and tonumber(score) > tonumber(ARGV[2]) then
                return {}
              end
            end
            local last = redis.call('ZRANGE', KEYS[2], 0, -1, 'WITHSCORES')
            local result = {}
            for i = 1, #last, 2 do
              local count = redis.call('HGET', KEYS[1], last[i])
              if count then
                result[#result + 1] = last[i]
                result[#result + 1] = count
                result[#result + 1] = last[i + 1]
              end
            end
            redis.call('DEL', KEYS[1], KEYS[2])
            redis.call('ZREM', KEYS[3], ARGV[1])
            return result
            """, List.class);

    /**
     * KEYS: count, last, active / ARGV: 회원 id, TTL(초), [피드 id, 횟수, 마지막 시각, ...].
     * 횟수는 더하고, 시각은 더 늦은 쪽을 둔다(GT). 그사이 새로 누른 클릭이 있어도 함께 남는다
     */
    static final RedisScript<Long> RESTORE = new DefaultRedisScript<>("""
            local latest = nil
            for i = 3, #ARGV, 3 do
              redis.call('HINCRBY', KEYS[1], ARGV[i], ARGV[i + 1])
              redis.call('ZADD', KEYS[2], 'GT', ARGV[i + 2], ARGV[i])
              if latest == nil or tonumber(ARGV[i + 2]) > tonumber(latest) then
                latest = ARGV[i + 2]
              end
            end
            if latest == nil then
              return 0
            end
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            redis.call('EXPIRE', KEYS[2], ARGV[2])
            redis.call('ZADD', KEYS[3], 'GT', latest, ARGV[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean record(Long userId, Long feedId, Instant clickedAt, Duration debounce, int maxFeeds) {
        try {
            Long counted = redisTemplate.execute(RECORD,
                    List.of(debounceKey(userId, feedId), countKey(userId), lastKey(userId), ACTIVE_KEY),
                    feedId.toString(), userId.toString(), Long.toString(clickedAt.toEpochMilli()),
                    Long.toString(debounce.toMillis()), Integer.toString(maxFeeds),
                    Long.toString(KEY_TTL.toSeconds()));
            return counted != null && counted == 1L;
        } catch (DataAccessException e) {
            log.warn("피드 클릭을 저장하지 못했습니다. 이 클릭은 버립니다. userId={}, feedId={}", userId, feedId, e);
            return false;
        }
    }

    @Override
    public List<Long> findIdleUserIds(Instant idleBefore, int limit) {
        try {
            Set<String> members = redisTemplate.opsForZSet()
                    .rangeByScore(ACTIVE_KEY, Double.NEGATIVE_INFINITY, idleBefore.toEpochMilli(), 0, limit);
            return members == null ? List.of() : members.stream().map(Long::valueOf).toList();
        } catch (DataAccessException e) {
            log.warn("피드 클릭을 반영할 회원을 찾지 못했습니다. 다음 확인 때 다시 찾습니다.", e);
            return List.of();
        }
    }

    @Override
    public List<CachedFeedClick> take(Long userId, Instant idleBefore) {
        try {
            List<?> values = redisTemplate.execute(TAKE, List.of(countKey(userId), lastKey(userId), ACTIVE_KEY),
                    userId.toString(), idleBefore == null ? "" : Long.toString(idleBefore.toEpochMilli()));
            List<CachedFeedClick> clicks = new ArrayList<>();
            for (int i = 0; values != null && i + 2 < values.size(); i += 3) {
                clicks.add(new CachedFeedClick(Long.valueOf(values.get(i).toString()),
                        Integer.parseInt(values.get(i + 1).toString()),
                        Instant.ofEpochMilli((long) Double.parseDouble(values.get(i + 2).toString()))));
            }
            return clicks;
        } catch (DataAccessException e) {
            log.warn("모아 둔 피드 클릭을 꺼내지 못했습니다. userId={}", userId, e);
            return List.of();
        }
    }

    @Override
    public void restore(Long userId, List<CachedFeedClick> clicks) {
        if (clicks.isEmpty()) {
            return;
        }
        List<String> args = new ArrayList<>();
        args.add(userId.toString());
        args.add(Long.toString(KEY_TTL.toSeconds()));
        for (CachedFeedClick click : clicks) {
            args.add(click.feedId().toString());
            args.add(Integer.toString(click.count()));
            args.add(Long.toString(click.lastClickedAt().toEpochMilli()));
        }
        try {
            redisTemplate.execute(RESTORE, List.of(countKey(userId), lastKey(userId), ACTIVE_KEY), args.toArray());
        } catch (DataAccessException e) {
            log.error("반영하지 못한 피드 클릭을 되돌리지 못했습니다. 클릭 {}건을 버립니다. userId={}", clicks.size(), userId, e);
        }
    }

    static String countKey(Long userId) {
        return "feed:click:count:" + userId;
    }

    static String lastKey(Long userId) {
        return "feed:click:last:" + userId;
    }

    static String debounceKey(Long userId, Long feedId) {
        return "feed:click:debounce:" + userId + ":" + feedId;
    }
}
