package com.trendizm.backend.admin.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RatingTraitAttributeTest {

    @Test
    @DisplayName("특성 항목 code가 사용자화 정보 질문 SQL에 있다(admin은 member 상수를 참조할 수 없어 값을 적어 둔다)")
    void 질문에_있는_항목() throws IOException {
        String sql;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("db/further-questions.sql")) {
            assertThat(in).isNotNull();
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(sql).contains(Arrays.stream(RatingTraitAttribute.values())
                .map(attribute -> "('" + attribute.code() + "', '")
                .toList());
    }
}
