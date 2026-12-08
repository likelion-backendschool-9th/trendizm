package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.feed.application.dto.FeedAdminSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedAdminService;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자용 피드 조회와 숨김(admin 패키지가 부르는 in 포트).
 * 데이터: A(공개, 썸네일 있음) → B(숨김) → C(공개) 순으로 저장한다
 */
@SpringBootTest
@Transactional
class FeedAdminServiceTest {

    @Autowired private FeedAdminService feedAdminService;
    @Autowired private FeedRepository feedRepository;
    @Autowired private EntityManager entityManager;

    private Long a;
    private Long b;
    private Long c;

    @BeforeEach
    void setUp() {
        a = feedRepository.save(Feed.create(FeedPlatform.instagram, "A1", FeedFormat.LONG, "A", "게시자", "a.jpg",
                "https://www.instagram.com/reel/A1/", 30, 100L, LocalDateTime.of(2026, 12, 1, 9, 0))).getId();
        Feed hidden = Feed.create(FeedPlatform.youtube, "B1", FeedFormat.SHORT, "B", null, null,
                "https://www.youtube.com/shorts/B1", null, null, null);
        hidden.hide();
        b = feedRepository.save(hidden).getId();
        c = feedRepository.save(Feed.create(FeedPlatform.youtube, "C1", FeedFormat.SHORT, "C", null, null,
                "https://www.youtube.com/shorts/C1", null, null, null)).getId();
    }

    @Test
    @DisplayName("목록은 최근에 저장한 피드부터 숨긴 피드도 준다. hidden이 true면 숨긴 피드만, false면 공개 피드만이다. 다른 도메인이 받도록 enum 대신 글자로 준다")
    void 목록() {
        PageResponse<FeedAdminSummary> all = feedAdminService.getFeeds(null, 0, 2);

        assertThat(all.content()).extracting(FeedAdminSummary::id).containsExactly(c, b);
        assertThat(all.totalElements()).isEqualTo(3);
        assertThat(all.hasNext()).isTrue();
        assertThat(feedAdminService.getFeeds(null, 1, 2).content()).extracting(FeedAdminSummary::id).containsExactly(a);
        assertThat(feedAdminService.getFeeds(true, 0, 20).content()).extracting(FeedAdminSummary::id).containsExactly(b);
        assertThat(feedAdminService.getFeeds(false, 0, 20).content()).extracting(FeedAdminSummary::id)
                .containsExactly(c, a);

        FeedAdminSummary first = feedAdminService.getFeeds(false, 0, 20).content().getLast();
        assertThat(first.platform()).isEqualTo("instagram");
        assertThat(first.format()).isEqualTo("LONG");
        assertThat(first.thumbnailUrl()).isEqualTo("/images/feeds/a.jpg");
        assertThat(first.hidden()).isFalse();
    }

    @Test
    @DisplayName("숨기고 풀면 상태가 바뀌고(변경 감지로 저장) 바꾼 피드를 준다. 이미 그 상태여도 오류 없이 그대로다")
    void 숨기기_풀기() {
        assertThat(feedAdminService.changeVisibility(a, true).hidden()).isTrue();
        assertThat(feedAdminService.changeVisibility(a, true).hidden()).isTrue();
        assertThat(status(a)).isEqualTo(FeedStatus.HIDDEN);

        assertThat(feedAdminService.changeVisibility(b, false).hidden()).isFalse();
        assertThat(status(b)).isEqualTo(FeedStatus.PUBLIC);
    }

    @Test
    @DisplayName("없는 피드를 숨기거나 풀면 FEED_NOT_FOUND")
    void 없는_피드() {
        assertThatThrownBy(() -> feedAdminService.changeVisibility(9_999_999L, true))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(FeedErrorCode.FEED_NOT_FOUND));
    }

    /** DB에 저장된 값을 보려고 영속성 컨텍스트를 비우고 읽는다 */
    private FeedStatus status(Long feedId) {
        entityManager.flush();
        entityManager.clear();
        return feedRepository.findById(feedId).orElseThrow().getStatus();
    }
}
