package com.trendizm.backend.ranking.application.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RankingLinkResponseTest {

    @Test
    @DisplayName("저장한 파일명은 /images/thumbs/ 주소로 바꾸고, 한글은 퍼센트 인코딩한다")
    void 파일명() {
        assertThat(RankingLinkResponse.thumbnailUrl("20261201-110000-instagram-food-두쫀쿠-01.jpg"))
                .isEqualTo("/images/thumbs/20261201-110000-instagram-food-%EB%91%90%EC%AB%80%EC%BF%A0-01.jpg");
    }

    @Test
    @DisplayName("예전에 넣은 이미지 주소는 그대로, 없으면 null")
    void 주소와_없음() {
        assertThat(RankingLinkResponse.thumbnailUrl("https://scontent.cdninstagram.com/v/a.jpg?x=1"))
                .isEqualTo("https://scontent.cdninstagram.com/v/a.jpg?x=1");
        assertThat(RankingLinkResponse.thumbnailUrl(null)).isNull();
        assertThat(RankingLinkResponse.thumbnailUrl("")).isNull();
    }
}
