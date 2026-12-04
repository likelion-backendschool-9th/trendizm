package com.trendizm.backend.member.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 사용자화 정보 질문은 운영용 db/further-questions.sql과 로컬용 data.example.sql 두 곳에 있다.
 * 한쪽만 고쳐 운영과 로컬의 질문이 달라지지 않게 같은 내용인지 확인한다.
 */
class FurtherQuestionSqlTest {

    @Test
    @DisplayName("data.example.sql에 db/further-questions.sql의 INSERT가 그대로 들어 있다")
    void 두_파일이_같다() throws IOException {
        String production = read("db/further-questions.sql");
        String local = read("data.example.sql");

        String inserts = production.substring(production.indexOf("INSERT INTO further_questions")).strip();
        assertThat(local).contains(inserts);
    }

    @Test
    @DisplayName("findProfiles가 쓰는 질문 code가 SQL에 있다")
    void 다른_도메인에_넘기는_질문() throws IOException {
        String production = read("db/further-questions.sql");

        assertThat(production).contains("('" + FurtherQuestionCatalog.AGE_GROUP + "',",
                "('" + FurtherQuestionCatalog.GENDER + "',", "('" + FurtherQuestionCatalog.MBTI + "',");
    }

    private static String read(String path) throws IOException {
        try (InputStream in = FurtherQuestionSqlTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).as(path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
