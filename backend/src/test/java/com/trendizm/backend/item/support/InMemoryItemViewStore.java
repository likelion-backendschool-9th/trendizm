package com.trendizm.backend.item.support;

import com.trendizm.backend.item.application.port.out.external.ItemViewStore;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 조회 기록. 테스트 환경에는 Redis가 없어서 메모리에 저장한다. 만료는 흉내 내지 않는다.
 * src/test에 있는 @Component라 모든 @SpringBootTest에서 RedisItemViewStore 대신 쓰인다(@Primary).
 */
@Primary
@Component
public class InMemoryItemViewStore implements ItemViewStore {

    private final Set<String> viewed = ConcurrentHashMap.newKeySet();

    @Override
    public boolean markViewed(Long questionId, Long userId) {
        return viewed.add(questionId + ":" + userId);
    }
}
