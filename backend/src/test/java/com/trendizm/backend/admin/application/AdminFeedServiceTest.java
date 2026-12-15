package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.admin.application.port.AdminFeedService;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 피드 목록 (#237). 피드는 수집으로만 만들어져서 저장소로 직접 넣는다 */
@SpringBootTest
@Transactional
class AdminFeedServiceTest {

    private static final String KEY = "관리자피드검색";

    @Autowired private AdminFeedService adminFeedService;
    @Autowired private FeedRepository feedRepository;

    @BeforeEach
    void setUp() {
        feedRepository.save(Feed.create(FeedPlatform.youtube, "AF1", FeedFormat.LONG, KEY + " 영상", "게시자", null,
                "https://www.youtube.com/watch?v=AF1", 30, 1L, null));
    }

    @Test
    @DisplayName("검색어 앞뒤의 보이지 않는 글자(NBSP·폭 없는 공백)는 admin이 지우고 feed에 넘긴다")
    void 검색어_앞뒤_공백() {
        assertThat(adminFeedService.getFeeds("all", null, null, " " + KEY + "​", null, 0, 20).content())
                .extracting(AdminFeedsResponse::title)
                .containsExactly(KEY + " 영상");
    }
}
