package com.trendizm.backend.embedding.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * embeddings 테이블. 여러 도메인(밈·아이템·순위 등)의 글을 AI 검색용 벡터로 바꿔 저장하는 공용 테이블이라,
 * 대상은 신고(accuses)처럼 target(대상 엔티티의 테이블 이름 상수) + target_id로 가리킨다(FK 없음).
 * - 벡터 칼럼(embedding vector(N))은 이 엔티티에 두지 않는다. 테스트 DB(H2)가 vector 타입을 모르기 때문이다.
 *   PostgreSQL에서는 앱이 시작할 때 칼럼과 HNSW 인덱스를 만들고(PgVectorSchemaInitializer), 벡터는 VectorStore가 읽고 쓴다.
 * - content_hash는 임베딩한 텍스트의 SHA-256이다. 텍스트와 모델이 같으면 Gemini를 다시 부르지 않는다.
 */
@Entity
@Table(name = "embeddings",
        uniqueConstraints = @UniqueConstraint(name = "uk_embeddings_target", columnNames = {"target", "target_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Embedding extends BaseTimeEntity {

    /** target 칼럼 길이 */
    public static final int MAX_TARGET_LENGTH = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 대상 테이블 이름. 예: "memes" */
    @Column(nullable = false, length = MAX_TARGET_LENGTH)
    private String target;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    /** 임베딩한 텍스트의 SHA-256 (16진수 64자) */
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    /** 임베딩 모델 이름. 모델을 바꾸면 다시 만든다. 예: gemini-embedding-001 */
    @Column(nullable = false, length = 50)
    private String model;

    private Embedding(String target, Long targetId, String contentHash, String model) {
        this.target = target;
        this.targetId = targetId;
        this.contentHash = contentHash;
        this.model = model;
    }

    public static Embedding create(String target, Long targetId, String contentHash, String model) {
        if (target == null || target.isBlank() || target.length() > MAX_TARGET_LENGTH) {
            throw new IllegalArgumentException("임베딩 대상 테이블 이름은 1~30자여야 합니다: " + target);
        }
        Objects.requireNonNull(targetId, "임베딩 대상 id는 필수입니다");
        return new Embedding(target, targetId, Objects.requireNonNull(contentHash), Objects.requireNonNull(model));
    }

    /** 같은 텍스트를 같은 모델로 이미 임베딩했는지 */
    public boolean isSame(String contentHash, String model) {
        return this.contentHash.equals(contentHash) && this.model.equals(model);
    }

    /** 텍스트나 모델이 바뀌어 다시 임베딩했다. 벡터는 VectorStore가 따로 바꾼다 */
    public void change(String contentHash, String model) {
        this.contentHash = Objects.requireNonNull(contentHash);
        this.model = Objects.requireNonNull(model);
    }
}
