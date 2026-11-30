package com.trendizm.backend.embedding.adapter.out.vector;

import com.trendizm.backend.embedding.application.dto.EmbeddingMatch;
import com.trendizm.backend.embedding.application.port.out.VectorStore;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * pgvector로 embeddings.embedding 칼럼을 읽고 쓴다. 벡터는 "[0.1,0.2,...]" 글자로 보내 ::vector로 바꾼다.
 * 검색은 코사인 거리(<=>) 순이라 HNSW 인덱스(vector_cosine_ops)를 탄다. 유사도 = 1 - 코사인 거리.
 * JdbcTemplate은 진행 중인 JPA 트랜잭션의 같은 연결을 쓰므로, 행 저장과 벡터 저장이 한 트랜잭션으로 묶인다.
 * 테스트 DB(H2)에는 벡터 칼럼이 없어서, 벡터를 다루는 테스트는 이 구현 대신 메모리 구현을 쓴다.
 */
@Component
@RequiredArgsConstructor
public class PgVectorStore implements VectorStore {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void save(String target, Long targetId, float[] vector) {
        jdbcTemplate.update("UPDATE embeddings SET embedding = ?::vector WHERE target = ? AND target_id = ?",
                toLiteral(vector), target, targetId);
    }

    @Override
    public void delete(String target, Long targetId) {
        jdbcTemplate.update("UPDATE embeddings SET embedding = NULL WHERE target = ? AND target_id = ?", target, targetId);
    }

    @Override
    public List<EmbeddingMatch> search(String target, String model, float[] query, int limit) {
        String literal = toLiteral(query);
        return jdbcTemplate.query("""
                        SELECT target_id, 1 - (embedding <=> ?::vector) AS similarity
                        FROM embeddings
                        WHERE target = ? AND model = ? AND embedding IS NOT NULL
                        ORDER BY embedding <=> ?::vector
                        LIMIT ?
                        """,
                (rs, rowNum) -> new EmbeddingMatch(rs.getLong("target_id"), rs.getDouble("similarity")),
                literal, target, model, literal, limit);
    }

    static String toLiteral(float[] vector) {
        StringBuilder literal = new StringBuilder(vector.length * 12).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                literal.append(',');
            }
            literal.append(vector[i]);
        }
        return literal.append(']').toString();
    }
}
