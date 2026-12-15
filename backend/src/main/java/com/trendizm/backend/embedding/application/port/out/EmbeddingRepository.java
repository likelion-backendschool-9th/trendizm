package com.trendizm.backend.embedding.application.port.out;

import com.trendizm.backend.embedding.domain.entity.Embedding;
import java.util.Optional;

/** 임베딩의 대상·해시·모델(벡터 제외). 구현체는 adapter/out/persistence/JpaEmbeddingRepository (Spring Data가 자동 구현) */
public interface EmbeddingRepository {

    /** 바로 INSERT해서 (target, target_id) UNIQUE 위반을 이 자리에서 알 수 있게 한다 */
    Embedding saveAndFlush(Embedding embedding);

    Optional<Embedding> findByTargetAndTargetId(String target, Long targetId);

    /** @return 지운 행 수 */
    long deleteByTargetAndTargetId(String target, Long targetId);
}
