package com.trendizm.backend.feed.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("피드 도메인 엔티티 값 다듬기와 검사")
class FeedEntityTest {

    @Test
    @DisplayName("피드 제목은 제어 문자를 지우고 줄바꿈을 공백으로 바꾸며 255자(코드 포인트)로 자른다. 공개 상태로 만든다")
    void 피드_제목() {
        Feed feed = create("  첫 줄\n둘째\u0000 줄 ");
        assertThat(feed.getTitle()).isEqualTo("첫 줄 둘째 줄");
        assertThat(feed.getStatus()).isEqualTo(FeedStatus.PUBLIC);

        String emoji = "😀".repeat(300);
        assertThat(create(emoji).getTitle().codePointCount(0, create(emoji).getTitle().length())).isEqualTo(255);
        assertThatThrownBy(() -> create(" \n "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("영상 ID가 64자를 넘거나 원본 주소가 500자를 넘으면 IllegalArgumentException")
    void 피드_길이() {
        assertThatThrownBy(() -> Feed.create(FeedPlatform.x, "1".repeat(65), FeedFormat.LONG, "제목", null, null,
                "https://x.com/i/status/1", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Feed.create(FeedPlatform.x, "1", FeedFormat.LONG, "제목", null, null,
                "https://x.com/" + "a".repeat(500), null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("정렬용 게시일은 게시일과 같고, 게시일을 모르면 UNKNOWN_PUBLISHED_AT(1970-01-01)이다")
    void 정렬용_게시일() {
        LocalDateTime publishedAt = LocalDateTime.of(2026, 12, 6, 15, 30);
        Feed known = Feed.create(FeedPlatform.x, "1", FeedFormat.LONG, "제목", null, null, "https://x.com/i/status/1",
                null, null, publishedAt);
        Feed unknown = Feed.create(FeedPlatform.x, "2", FeedFormat.LONG, "제목", null, null, "https://x.com/i/status/2",
                null, null, null);

        assertThat(known.getSortPublishedAt()).isEqualTo(publishedAt);
        assertThat(unknown.getPublishedAt()).isNull();
        assertThat(unknown.getSortPublishedAt()).isEqualTo(Feed.UNKNOWN_PUBLISHED_AT)
                .isEqualTo(LocalDateTime.of(1970, 1, 1, 0, 0));
    }

    @Test
    @DisplayName("피드를 숨기면 HIDDEN, 풀면 PUBLIC이다. 같은 상태로 다시 바꿔도 그대로다")
    void 피드_숨기기() {
        Feed feed = create("제목");

        feed.hide();
        feed.hide();
        assertThat(feed.getStatus()).isEqualTo(FeedStatus.HIDDEN);
        assertThat(feed.isHidden()).isTrue();

        feed.show();
        assertThat(feed.getStatus()).isEqualTo(FeedStatus.PUBLIC);
        assertThat(feed.isHidden()).isFalse();
    }

    @Test
    @DisplayName("썸네일은 파일명만 받는다. /나 \\가 들어간 주소·경로이거나 비었거나 500자를 넘으면 IllegalArgumentException")
    void 피드_썸네일() {
        assertThat(withThumbnail("20261206-153000-feeds-youtube-a.jpg").getThumbnail())
                .isEqualTo("20261206-153000-feeds-youtube-a.jpg");
        assertThat(withThumbnail(null).getThumbnail()).isNull();
        for (String thumbnail : new String[] {"/images/feeds/a.jpg", "a\\b.jpg", " ", "a".repeat(497) + ".jpg"}) {
            assertThatThrownBy(() -> withThumbnail(thumbnail)).as(thumbnail)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("클러스터 이름은 제어 문자와 앞뒤 공백만 지우고, #·가운데 공백·대소문자는 그대로 둔다. 50자를 넘으면 쓰지 않는다")
    void 클러스터_이름() {
        assertThat(Cluster.normalizeName("  #청주 맛집 ")).contains("#청주 맛집");
        assertThat(Cluster.normalizeName("NASA\t")).contains("NASA");
        assertThat(Cluster.normalizeName("방\u0000어")).contains("방어");
        assertThat(Cluster.normalizeName("가".repeat(50))).isPresent();
        assertThat(Cluster.normalizeName("가".repeat(51))).isEmpty();
        assertThat(Cluster.normalizeName("  ")).isEmpty();
        assertThat(Cluster.normalizeName(null)).isEmpty();

        Cluster cluster = Cluster.create(" 맛집 ");
        assertThat(cluster.getName()).isEqualTo("맛집");
        assertThat(cluster.isPublic()).isFalse();
        assertThatThrownBy(() -> Cluster.create(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("수집 설정은 플랫폼이 있어야 하고, count·times는 비우거나 1 이상, sortOrder는 100자 이하다")
    void 수집_설정() {
        FeedCollectStatus collect = FeedCollectStatus.create(FeedPlatform.youtube, 100, null, null, true);
        assertThat(collect.getPlatform()).isEqualTo(FeedPlatform.youtube);
        assertThat(collect.getCount()).isEqualTo(100);
        assertThat(collect.isStatus()).isTrue();

        assertThatThrownBy(() -> FeedCollectStatus.create(null, 100, null, null, true))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> FeedCollectStatus.create(FeedPlatform.x, 0, null, null, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedCollectStatus.create(FeedPlatform.x, null, null, 0, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedCollectStatus.create(FeedPlatform.x, null, "a".repeat(101), null, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("수집 여부와 설정을 바꾼다. 설정은 세 값을 한꺼번에 바꾸고, 값이 어긋나면 아무것도 바꾸지 않는다")
    void 수집_설정_변경() {
        FeedCollectStatus collect = FeedCollectStatus.create(FeedPlatform.tiktok, 100, "viewCount", 2, false);

        collect.changeStatus(true);
        assertThat(collect.isStatus()).isTrue();

        collect.updateSettings(50, null, 4);
        assertThat(collect.getCount()).isEqualTo(50);
        assertThat(collect.getSortOrder()).isNull();
        assertThat(collect.getTimes()).isEqualTo(4);
        assertThat(collect.isStatus()).isTrue();

        assertThatThrownBy(() -> collect.updateSettings(30, "date", 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(collect.getCount()).isEqualTo(50);
        assertThat(collect.getSortOrder()).isNull();
        assertThat(collect.getTimes()).isEqualTo(4);
    }

    @Test
    @DisplayName("사용자 클러스터는 사용자 id와 클러스터 id가 모두 있어야 하고, 연관도는 1~100이다")
    void 사용자_클러스터() {
        UserCluster userCluster = UserCluster.create(1L, 2L, 100);
        assertThat(userCluster.getUserId()).isEqualTo(1L);
        assertThat(userCluster.getClusterId()).isEqualTo(2L);
        assertThat(userCluster.getRelevance()).isEqualTo(100);
        assertThatThrownBy(() -> UserCluster.create(null, 2L, 50))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> UserCluster.create(1L, 2L, 101))
                .isInstanceOf(IllegalArgumentException.class);

        userCluster.changeRelevance(1);
        assertThat(userCluster.getRelevance()).isEqualTo(1);
        assertThatThrownBy(() -> userCluster.changeRelevance(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(userCluster.getRelevance()).isEqualTo(1);
    }

    @Test
    @DisplayName("피드 클러스터의 연관도는 1~100이다")
    void 피드_클러스터_연관도() {
        assertThat(FeedCluster.create(1L, 2L, 1).getRelevance()).isEqualTo(1);
        assertThat(FeedCluster.create(1L, 2L, 100).getRelevance()).isEqualTo(100);
        assertThatThrownBy(() -> FeedCluster.create(1L, 2L, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedCluster.create(1L, 2L, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("피드 클릭은 횟수를 더하고 마지막으로 누른 시각은 더 늦은 쪽으로 둔다. 횟수는 1 이상이다")
    void 피드_클릭() {
        LocalDateTime nine = LocalDateTime.of(2026, 12, 7, 9, 0);
        FeedClick click = FeedClick.create(1L, 2L, 3, nine, Instant.parse("2026-12-07T00:00:00Z"));
        assertThat(click.getClickCount()).isEqualTo(3);
        assertThat(click.getLastClickedAt()).isEqualTo(nine);

        click.addClicks(2, nine.minusMinutes(1));
        assertThat(click.getClickCount()).isEqualTo(5);
        assertThat(click.getLastClickedAt()).isEqualTo(nine);
        click.addClicks(1, nine.plusMinutes(1));
        assertThat(click.getLastClickedAt()).isEqualTo(nine.plusMinutes(1));

        assertThatThrownBy(() -> click.addClicks(0, nine))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedClick.create(1L, 2L, 0, nine, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("피드 클릭 id는 UUID v7이다. 앞 48비트가 만든 시각(밀리초)이라 늦게 만든 id가 더 크다")
    void 피드_클릭_id() {
        Instant time = Instant.parse("2026-12-07T01:02:03.456Z");
        UUID id = FeedClick.timeOrderedId(time);
        UUID later = FeedClick.timeOrderedId(time.plusMillis(1));

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(time.toEpochMilli());
        assertThat(id.toString()).startsWith(String.format("%08x-%04x", time.toEpochMilli() >>> 16,
                time.toEpochMilli() & 0xFFFF));
        assertThat(later.toString()).isGreaterThan(id.toString());
        assertThat(FeedClick.timeOrderedId(time)).isNotEqualTo(id);
    }

    private static Feed create(String title) {
        return Feed.create(FeedPlatform.youtube, "f1-BaZrAS64", FeedFormat.SHORT, title, "채널", null,
                "https://www.youtube.com/shorts/f1-BaZrAS64", 59, 100L, null);
    }

    private static Feed withThumbnail(String thumbnail) {
        return Feed.create(FeedPlatform.youtube, "f1-BaZrAS64", FeedFormat.SHORT, "제목", null, thumbnail,
                "https://www.youtube.com/shorts/f1-BaZrAS64", null, null, null);
    }
}
