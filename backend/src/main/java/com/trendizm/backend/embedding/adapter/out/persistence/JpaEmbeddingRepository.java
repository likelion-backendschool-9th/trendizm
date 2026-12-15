package com.trendizm.backend.embedding.adapter.out.persistence;

import com.trendizm.backend.embedding.application.port.out.EmbeddingRepository;
import com.trendizm.backend.embedding.domain.entity.Embedding;
import org.springframework.data.jpa.repository.JpaRepository;

/** EmbeddingRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaEmbeddingRepository extends JpaRepository<Embedding, Long>, EmbeddingRepository {
}
