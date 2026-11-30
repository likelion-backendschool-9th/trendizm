package com.trendizm.backend.embedding.application;

import com.trendizm.backend.embedding.application.dto.EmbeddingMatch;
import com.trendizm.backend.embedding.application.port.out.VectorStore;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 테스트용 VectorStore. 테스트 DB(H2)에는 벡터 칼럼이 없어서 PgVectorStore 대신 쓴다.
 * 모델은 저장하지 않는다(검색 때 넘긴 모델은 무시한다). 유사도는 pgvector와 같은 코사인 유사도다.
 */
public class InMemoryVectorStore implements VectorStore {

    private final Map<String, float[]> vectors = new ConcurrentHashMap<>();

    private static String key(String target, Long targetId) {
        return target + ":" + targetId;
    }

    @Override
    public void save(String target, Long targetId, float[] vector) {
        vectors.put(key(target, targetId), vector.clone());
    }

    @Override
    public void delete(String target, Long targetId) {
        vectors.remove(key(target, targetId));
    }

    @Override
    public List<EmbeddingMatch> search(String target, String model, float[] query, int limit) {
        return vectors.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(target + ":"))
                .map(entry -> new EmbeddingMatch(
                        Long.parseLong(entry.getKey().substring(target.length() + 1)), cosine(entry.getValue(), query)))
                .sorted(Comparator.comparingDouble(EmbeddingMatch::similarity).reversed())
                .limit(limit)
                .toList();
    }

    public float[] get(String target, Long targetId) {
        return vectors.get(key(target, targetId));
    }

    public void clear() {
        vectors.clear();
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
