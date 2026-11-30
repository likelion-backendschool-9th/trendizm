package com.trendizm.backend.embedding.application.port.out;

import com.trendizm.backend.embedding.application.dto.EmbeddingMatch;
import java.util.List;

/**
 * embeddings 테이블의 벡터 칼럼을 읽고 쓴다. 구현체는 adapter/out/vector/PgVectorStore (PostgreSQL pgvector, 네이티브 SQL).
 * 테스트 DB(H2)에는 벡터 칼럼이 없어서, 벡터를 다루는 테스트는 메모리 구현으로 바꿔 쓴다.
 */
public interface VectorStore {

    /** 이미 있는 embeddings 행(target, targetId)의 벡터를 바꾼다. 행은 EmbeddingRepository가 먼저 만든다 */
    void save(String target, Long targetId, float[] vector);

    /** 벡터를 지운다. 행이 없으면 아무것도 하지 않는다 */
    void delete(String target, Long targetId);

    /** target 중 model로 만든 벡터에서 query와 가까운 순으로 limit개 */
    List<EmbeddingMatch> search(String target, String model, float[] query, int limit);
}
