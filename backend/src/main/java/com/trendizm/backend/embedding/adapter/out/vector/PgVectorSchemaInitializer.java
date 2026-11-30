package com.trendizm.backend.embedding.adapter.out.vector;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 앱이 시작할 때(테이블은 ddl-auto가 먼저 만든다) PostgreSQL이면 벡터 확장·칼럼·인덱스를 만든다. 이미 있으면 그대로 둔다.
 * - 엔티티(Embedding)에 벡터 칼럼을 두지 않아서 ddl-auto가 만들지 못한다(테스트 DB인 H2가 vector 타입을 모름).
 * - H2 등 PostgreSQL이 아니면 아무것도 하지 않는다.
 * - 확장 생성 권한이 없는 등으로 실패하면 로그만 남기고 앱은 계속 뜬다. 그때는 임베딩 저장·검색만 실패한다.
 * - 차원(trendizm.embedding.dimensions)을 바꾸면 이미 만든 칼럼은 바뀌지 않는다. 운영 DB에서 직접 바꾸고 임베딩을 다시 채운다.
 */
@Slf4j
@Component
public class PgVectorSchemaInitializer implements ApplicationRunner {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final int dimensions;

    public PgVectorSchemaInitializer(DataSource dataSource, JdbcTemplate jdbcTemplate,
                                     @Value("${trendizm.embedding.dimensions:768}") int dimensions) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
        this.dimensions = dimensions;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!isPostgres()) {
            return;
        }
        try {
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
            jdbcTemplate.execute("ALTER TABLE embeddings ADD COLUMN IF NOT EXISTS embedding vector(" + dimensions + ")");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_embeddings_hnsw ON embeddings "
                    + "USING hnsw (embedding vector_cosine_ops)");
        } catch (RuntimeException e) {
            log.error("pgvector 칼럼·인덱스를 만들지 못했습니다. AI 검색용 임베딩 저장·검색이 실패합니다", e);
        }
    }

    private boolean isPostgres() {
        try (Connection connection = dataSource.getConnection()) {
            return "PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
        } catch (SQLException e) {
            log.warn("DB 종류를 확인하지 못해 pgvector 준비를 건너뜁니다", e);
            return false;
        }
    }
}
