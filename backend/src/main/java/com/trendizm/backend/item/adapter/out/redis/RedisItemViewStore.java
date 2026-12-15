package com.trendizm.backend.item.adapter.out.redis;

import com.trendizm.backend.item.application.port.out.external.ItemViewStore;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis에 item:view:{질문 글 id}:{회원 id}를 24시간 둔다. 다시 봐도 만료 시간은 늘리지 않는다(처음 본 때부터 24시간).
 * 확인과 저장을 한 번에 하므로(SET NX) 같은 회원이 동시에 열어도 한 번만 true다.
 * Redis가 응답하지 않으면 true로 본다. 조회수가 한 번 더 오르더라도 글은 볼 수 있어야 하기 때문이다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisItemViewStore implements ItemViewStore {

    static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean markViewed(Long questionId, Long userId) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key(questionId, userId), "1", TTL));
        } catch (DataAccessException e) {
            log.warn("질문 글 조회 기록을 저장하지 못했습니다. 조회수를 올립니다. questionId={}", questionId, e);
            return true;
        }
    }

    private static String key(Long questionId, Long userId) {
        return "item:view:" + questionId + ":" + userId;
    }
}
