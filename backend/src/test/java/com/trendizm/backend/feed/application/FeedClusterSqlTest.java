package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.feed.application.port.in.lib.PreferenceQuestions;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 클러스터 초기값 SQL(db/feed-clusters.sql)이 로컬 초기 데이터, 코드의 질문 목록과 맞는지 */
class FeedClusterSqlTest {

    @Test
    @DisplayName("data.example.sql에 db/feed-clusters.sql의 INSERT가 그대로 들어 있다")
    void 두_파일이_같다() throws IOException {
        String production = read("db/feed-clusters.sql");
        String local = read("data.example.sql");

        String insert = production.substring(production.indexOf("INSERT INTO clusters")).strip();
        assertThat(local).contains(insert);
    }

    @Test
    @DisplayName("SQL이 고르는 질문 code가 PreferenceQuestions.CODES와 같고, 질문 SQL에 모두 있다")
    void 질문_code() throws IOException {
        String codes = PreferenceQuestions.CODES.stream().map(code -> "'" + code + "'")
                .collect(Collectors.joining(", ", "q.code IN (", ")"));
        assertThat(read("db/feed-clusters.sql")).contains(codes);

        String questions = read("db/further-questions.sql");
        PreferenceQuestions.CODES.forEach(code -> assertThat(questions).contains("('" + code + "',"));
    }

    private static String read(String path) throws IOException {
        try (InputStream in = FeedClusterSqlTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).as(path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
