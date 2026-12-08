package com.trendizm.backend.feed.application.port.in.lib;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.feed.application.port.in.lib.FeedCursor.OpenKey;
import com.trendizm.backend.feed.application.port.in.lib.FeedCursor.PersonalKey;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("피드 목록 커서")
class FeedCursorTest {

    private static final LocalDateTime PUBLISHED = LocalDateTime.of(2026, 12, 3, 9, 0, 0, 123_456_000);

    @Test
    @DisplayName("두 목록의 위치를 글자 그대로 쓰고 다시 읽는다. 게시일은 마이크로초까지 남는다")
    void 쓰고_읽기() {
        FeedCursor both = new FeedCursor(new PersonalKey(9500, PUBLISHED, 42), new OpenKey(PUBLISHED, 7));
        String text = both.format();

        assertThat(text).isEqualTo("p9500_1796288400123456_42.o1796288400123456_7");
        assertThat(FeedCursor.parse(text)).contains(both);

        FeedCursor openOnly = new FeedCursor(null, new OpenKey(LocalDateTime.of(1970, 1, 1, 0, 0), 3));
        assertThat(openOnly.format()).isEqualTo("p-.o0_3");
        assertThat(FeedCursor.parse("p-.o0_3")).contains(openOnly);
        assertThat(FeedCursor.FIRST.format()).isEqualTo("p-.o-");
    }

    @Test
    @DisplayName("커서가 없으면 처음부터다. 1970년 전 게시일(음수)도 읽는다")
    void 처음과_음수() {
        assertThat(FeedCursor.parse(null)).contains(FeedCursor.FIRST);
        assertThat(FeedCursor.parse("p1_-1000000_2.o-")).contains(
                new FeedCursor(new PersonalKey(1, LocalDateTime.of(1969, 12, 31, 23, 59, 59), 2), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "p-", "p-.o", "p1_2.o-", "p-.o1", "p-.o1_2_3", "P-.o-", "p-.o-.",
            " p-.o-", "p-1_2_3.o-", "p1_2_-3.o-", "p-.o1_-2", "p-.o99999999999999999999_1",
            "p9223372036854775808_0_1.o-", "cC0tLm8t"})
    @DisplayName("형식이 틀리거나 값이 범위를 넘으면 읽지 않는다")
    void 틀린_커서(String text) {
        assertThat(FeedCursor.parse(text)).isEmpty();
    }
}
