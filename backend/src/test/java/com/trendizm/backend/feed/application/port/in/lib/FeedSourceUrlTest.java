package com.trendizm.backend.feed.application.port.in.lib;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.feed.application.port.in.lib.FeedSourceUrl.FeedSource;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("피드 수집 대상 주소 해석과 썸네일 파일명")
class FeedSourceUrlTest {

    @ParameterizedTest(name = "{0} → {1} {2}")
    @CsvSource({
            "https://www.youtube.com/watch?v=IVdyt2pNxn8, youtube, IVdyt2pNxn8",
            "https://www.youtube.com/watch?feature=share&v=IVdyt2pNxn8&t=10, youtube, IVdyt2pNxn8",
            "https://m.youtube.com/watch?v=IVdyt2pNxn8, youtube, IVdyt2pNxn8",
            "https://www.youtube.com/shorts/f1-BaZrAS64, youtube, f1-BaZrAS64",
            "https://youtube.com/shorts/f1-BaZrAS64/, youtube, f1-BaZrAS64",
            "https://youtu.be/f1-BaZrAS64, youtube, f1-BaZrAS64",
            "https://www.youtube.com/live/IVdyt2pNxn8, youtube, IVdyt2pNxn8",
            "https://www.instagram.com/p/DZ-CbJXOuf9/, instagram, DZ-CbJXOuf9",
            "https://www.instagram.com/haniljubang/reel/DgglpMLzLCk/, instagram, DgglpMLzLCk",
            "https://instagram.com/reels/DgglpMLzLCk, instagram, DgglpMLzLCk",
            "https://x.com/i/status/1861234567890, x, 1861234567890",
            "https://twitter.com/nasa/status/1861234567890/video/1, x, 1861234567890",
            "https://mobile.twitter.com/nasa/status/1861234567890, x, 1861234567890",
            "https://www.tiktok.com/@nasa/video/7705574810113314061, tiktok, 7705574810113314061",
            "https://www.tiktok.com/@na.sa_1/video/7705574810113314061?lang=ko, tiktok, 7705574810113314061",
    })
    @DisplayName("영상 게시물 주소에서 플랫폼과 영상 ID를 꺼낸다")
    void 영상_주소(String url, String platform, String externalId) {
        assertThat(FeedSourceUrl.parse(url))
                .contains(new FeedSource(FeedPlatform.valueOf(platform), externalId));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "",
            "not a url",
            "ftp://www.youtube.com/watch?v=IVdyt2pNxn8",
            "https://www.youtube.com/watch?v=short",
            "https://www.youtube.com/@channel",
            "https://www.instagram.com/haniljubang/",
            "https://www.threads.com/@a/post/B1",
            "https://x.com/nasa",
            "https://www.tiktok.com/@nasa/photo/7705574810113314061",
            "https://vt.tiktok.com/ZSabc/",
            "https://evil.com/watch?v=IVdyt2pNxn8",
            "https://www.youtube.com.evil.com/shorts/f1-BaZrAS64",
    })
    @DisplayName("영상 게시물 주소가 아니면 empty")
    void 영상이_아닌_주소(String url) {
        assertThat(FeedSourceUrl.parse(url)).isEmpty();
    }

    @Test
    @DisplayName("썸네일 파일명은 결과 폴더의 날짜·시각, feeds, 플랫폼, 영상 ID다")
    void 썸네일_파일명() {
        assertThat(FeedThumbnailFilename.of("feeds_20261206_153000", FeedPlatform.instagram, "DgglpMLzLCk", "jpg"))
                .isEqualTo("20261206-153000-feeds-instagram-DgglpMLzLCk.jpg");
        assertThatThrownBy(() -> FeedThumbnailFilename.of("../feeds_20261206_153000", FeedPlatform.x, "1", "jpg"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedThumbnailFilename.of("feeds_20261206_153000", FeedPlatform.x, "../1", "jpg"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedThumbnailFilename.of("feeds_20261206_153000", FeedPlatform.x, "1", "j/pg"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
