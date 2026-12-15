package com.trendizm.backend.ranking.application.port.in.lib;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.ranking.domain.enums.Platform;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RankingThumbnailFilenameTest {

    private static final LocalDateTime COLLECTED_AT = LocalDateTime.of(2026, 12, 1, 11, 13, 23);

    @Test
    @DisplayName("수집일-수집 시각-플랫폼-카테고리-키워드-표시 순서(sortOrder + 1, 두 자리).확장자")
    void 형식() {
        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.instagram, "food", "두쫀쿠", 0, "jpg"))
                .isEqualTo("20261201-111323-instagram-food-두쫀쿠-01.jpg");
        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.youtube, "music", "Girl Grip", 9, "webp"))
                .isEqualTo("20261201-111323-youtube-music-Girl_Grip-10.webp");
        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.youtube, "music", "Girl Grip", 99, "webp"))
                .isEqualTo("20261201-111323-youtube-music-Girl_Grip-100.webp");
    }

    @Test
    @DisplayName("slug는 영문 소문자·숫자·하이픈이면 그대로 쓰고, 다른 글자가 있으면 글자·숫자만 남긴다")
    void 카테고리_slug() {
        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.youtube, "film-animation", "두쫀쿠", 0, "jpg"))
                .isEqualTo("20261201-111323-youtube-film-animation-두쫀쿠-01.jpg");
        assertThat(RankingThumbnailFilename.slug("Food/Bad")).isEqualTo("Food_Bad");
        assertThat(RankingThumbnailFilename.slug("-food-")).isEqualTo("food");
        assertThat(RankingThumbnailFilename.slug("a".repeat(31))).isEqualTo("a".repeat(30));
        assertThat(RankingThumbnailFilename.slug(null)).isEqualTo("category");
    }

    @Test
    @DisplayName("공백·/·.·특수문자는 _로 바꾸고, 이어진 _는 하나로 줄이고, 앞뒤 _는 지운다")
    void 특수문자() {
        assertThat(RankingThumbnailFilename.clean("밀가루 케익", 40, "keyword")).isEqualTo("밀가루_케익");
        assertThat(RankingThumbnailFilename.clean("../../etc/passwd", 40, "keyword")).isEqualTo("etc_passwd");
        assertThat(RankingThumbnailFilename.clean(" copy\npaste #챌린지! ", 40, "keyword")).isEqualTo("copy_paste_챌린지");
        assertThat(RankingThumbnailFilename.clean("🔥🔥", 40, "keyword")).isEqualTo("keyword");
        assertThat(RankingThumbnailFilename.clean(null, 40, "keyword")).isEqualTo("keyword");
    }

    @Test
    @DisplayName("한글은 NFC로 맞춘다. 자모가 나뉜(NFD) 키워드도 같은 파일명이 된다")
    void 유니코드_정규화() {
        String decomposed = Normalizer.normalize("두쫀쿠", Normalizer.Form.NFD);

        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.instagram, "food", decomposed, 0, "jpg"))
                .isEqualTo("20261201-111323-instagram-food-두쫀쿠-01.jpg");
    }

    @Test
    @DisplayName("키워드는 40자까지, 파일명은 200바이트 안으로 줄인다")
    void 길이_제한() {
        String filename = RankingThumbnailFilename.of(COLLECTED_AT, Platform.instagram, "food", "가".repeat(100), 0, "jpg");

        assertThat(filename).startsWith("20261201-111323-instagram-food-" + "가".repeat(40)).endsWith("-01.jpg");
        assertThat(filename.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(RankingThumbnailFilename.MAX_BYTES);
    }

    @Test
    @DisplayName("링크 id를 붙인 이름과 직접 올린 이름: 표시 순서 뒤에 L{링크 id}(와 올린 시각)를 붙이고, 길이 제한은 같다")
    void 꼬리표() {
        assertThat(RankingThumbnailFilename.forLink(COLLECTED_AT, Platform.instagram, "food", "두쫀쿠", 0, 123L, "jpg"))
                .isEqualTo("20261201-111323-instagram-food-두쫀쿠-01-L123.jpg");
        assertThat(RankingThumbnailFilename.uploaded(COLLECTED_AT, Platform.instagram, "food", "두쫀쿠", 1, 123L,
                LocalDateTime.of(2026, 12, 3, 15, 30, 12), "png"))
                .isEqualTo("20261201-111323-instagram-food-두쫀쿠-02-L123-20261203153012.png");

        String filename = RankingThumbnailFilename.uploaded(COLLECTED_AT, Platform.instagram, "food", "가".repeat(100), 0,
                Long.MAX_VALUE, LocalDateTime.of(2026, 12, 3, 15, 30, 12), "webp");
        assertThat(filename).endsWith("-01-L" + Long.MAX_VALUE + "-20261203153012.webp");
        assertThat(filename.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(RankingThumbnailFilename.MAX_BYTES);
    }

    @Test
    @DisplayName("키워드의 -는 _로 바뀌어서, 꼬리표가 없는 이름과 있는 이름, slug의 -와 키워드의 -는 겹치지 않는다")
    void 꼬리표가_있으면_겹치지_않음() {
        // 키워드 "a-01-L5"로 만든 이름이 키워드 "a", 링크 5의 forLink 이름과 같아지지 않는다
        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.instagram, "food", "a-01-L5", 0, "jpg"))
                .isEqualTo("20261201-111323-instagram-food-a_01_L5-01.jpg")
                .isNotEqualTo(RankingThumbnailFilename.forLink(COLLECTED_AT, Platform.instagram, "food", "a", 0, 5L, "jpg"));
        // slug "food-a" + 키워드 "b"와 slug "food" + 키워드 "a-b"
        assertThat(RankingThumbnailFilename.of(COLLECTED_AT, Platform.instagram, "food-a", "b", 0, "jpg"))
                .isEqualTo("20261201-111323-instagram-food-a-b-01.jpg")
                .isNotEqualTo(RankingThumbnailFilename.of(COLLECTED_AT, Platform.instagram, "food", "a-b", 0, "jpg"));
    }

    @Test
    @DisplayName("thumbnail 값이 저장한 파일명인지: 주소(https://...)와 null·빈 값은 아니다")
    void 저장한_파일명인지() {
        assertThat(RankingThumbnailFilename.isStoredFilename("20261201-111323-instagram-food-두쫀쿠-01.jpg")).isTrue();
        assertThat(RankingThumbnailFilename.isStoredFilename("20261201-instagram-food-두쫀쿠-1.jpg")).isTrue();
        assertThat(RankingThumbnailFilename.isStoredFilename("https://scontent.cdninstagram.com/v/a.jpg")).isFalse();
        assertThat(RankingThumbnailFilename.isStoredFilename(null)).isFalse();
        assertThat(RankingThumbnailFilename.isStoredFilename(" ")).isFalse();
    }
}
