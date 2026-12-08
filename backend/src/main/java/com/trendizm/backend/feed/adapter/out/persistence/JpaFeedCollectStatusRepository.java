package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.FeedCollectStatusRepository;
import com.trendizm.backend.feed.domain.entity.FeedCollectStatus;
import org.springframework.data.jpa.repository.JpaRepository;

/** FeedCollectStatusRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 FeedCollectStatusRepository만 안다. */
public interface JpaFeedCollectStatusRepository
        extends JpaRepository<FeedCollectStatus, Long>, FeedCollectStatusRepository {
}
