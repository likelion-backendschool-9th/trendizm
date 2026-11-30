package com.trendizm.backend.lookup.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** 운영에서는 ddl-auto: update가 같은 정의로 인덱스를 만든다. 테스트에서는 엔티티 정의가 의도대로인지 H2 스키마로 확인한다 */
@SpringBootTest
class MemeIndexTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("최근 목록·검색 정렬용 인덱스 idx_memes_created_at가 (created_at DESC, id DESC)로 만들어진다")
    void 최근순_인덱스() {
        List<String> columns = jdbcTemplate.queryForList("""
                SELECT LOWER(column_name) || ' ' || ordering_specification
                FROM information_schema.index_columns
                WHERE LOWER(index_name) = 'idx_memes_created_at' AND LOWER(table_name) = 'memes'
                ORDER BY ordinal_position
                """, String.class);

        assertThat(columns).containsExactly("created_at DESC", "id DESC");
    }
}
