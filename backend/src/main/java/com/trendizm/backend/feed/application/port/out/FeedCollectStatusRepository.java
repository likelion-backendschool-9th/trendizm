package com.trendizm.backend.feed.application.port.out;

import com.trendizm.backend.feed.domain.entity.FeedCollectStatus;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.util.Optional;

/**
 * 구현체는 adapter/out/persistence/JpaFeedCollectStatusRepository (Spring Data가 자동 구현).
 * 설정을 바꿀 때는 findByPlatform으로 찾은 엔티티의 changeStatus·updateSettings를 부른다(변경 감지로 저장).
 */
public interface FeedCollectStatusRepository {

    FeedCollectStatus save(FeedCollectStatus feedCollectStatus);

    /** 플랫폼의 수집 설정. 플랫폼마다 한 줄이다(platform unique) */
    Optional<FeedCollectStatus> findByPlatform(FeedPlatform platform);
}
