package com.trendizm.backend.embedding.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.embedding.application.dto.EmbeddingMatch;
import com.trendizm.backend.embedding.application.dto.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.exception.EmbeddingErrorCode;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.embedding.application.port.out.EmbeddingGenerator;
import com.trendizm.backend.embedding.domain.enums.EmbeddingTask;
import com.trendizm.backend.global.error.BusinessException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * AI 기능을 켠 상태(trendizm.ai.enabled=true). Gemini는 가짜(EmbeddingGenerator mock), 벡터는 메모리에 저장한다.
 * 저장은 트랜잭션 밖에서 짧은 트랜잭션으로 커밋되므로 테스트 트랜잭션으로 롤백하지 않고 끝날 때 직접 지운다.
 */
@SpringBootTest
@TestPropertySource(properties = "trendizm.ai.enabled=true")
class EmbeddingServiceTest {

    private static final String TARGET = "memes";
    private static final String MODEL = "test-embedding";

    @TestConfiguration
    static class VectorStoreConfig {

        @Bean
        @Primary
        InMemoryVectorStore inMemoryVectorStore() {
            return new InMemoryVectorStore();
        }
    }

    @Autowired
    private EmbeddingService embeddingService;

    @Autowired
    private InMemoryVectorStore vectorStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private EmbeddingGenerator embeddingGenerator;

    @BeforeEach
    void setUp() {
        when(embeddingGenerator.isConfigured()).thenReturn(true);
        when(embeddingGenerator.model()).thenReturn(MODEL);
        when(embeddingGenerator.embed(anyString(), any())).thenReturn(new float[] {1, 0, 0});
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM embeddings");
        vectorStore.clear();
    }

    private Map<String, Object> row(Long targetId) {
        return jdbcTemplate.queryForMap("SELECT content_hash, model FROM embeddings WHERE target = ? AND target_id = ?",
                TARGET, targetId);
    }

    @Test
    @DisplayName("저장하면 대상·해시·모델을 남기고 벡터를 저장한다. 문서용(DOCUMENT)으로 임베딩한다")
    void 저장() {
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "  단어: 럭키비키  "));

        assertThat(embeddingService.isEnabled()).isTrue();
        verify(embeddingGenerator).embed("단어: 럭키비키", EmbeddingTask.DOCUMENT);
        assertThat(row(1L)).containsEntry("model", MODEL);
        assertThat((String) row(1L).get("content_hash")).hasSize(64);
        assertThat(vectorStore.get(TARGET, 1L)).containsExactly(1, 0, 0);
    }

    @Test
    @DisplayName("텍스트와 모델이 그대로면 Gemini를 다시 부르지 않고, 텍스트가 바뀌면 다시 만들어 해시와 벡터를 바꾼다")
    void 같은_텍스트는_다시_만들지_않는다() {
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키"));
        String firstHash = (String) row(1L).get("content_hash");
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키"));
        verify(embeddingGenerator, times(1)).embed(anyString(), any());

        when(embeddingGenerator.embed(anyString(), any())).thenReturn(new float[] {0, 1, 0});
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키\n의견: 긍정"));

        verify(embeddingGenerator, times(2)).embed(anyString(), any());
        assertThat(row(1L).get("content_hash")).isNotEqualTo(firstHash);
        assertThat(vectorStore.get(TARGET, 1L)).containsExactly(0, 1, 0);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM embeddings", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("모델이 바뀌면 텍스트가 같아도 다시 만든다")
    void 모델이_바뀌면_다시_만든다() {
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키"));
        when(embeddingGenerator.model()).thenReturn("new-model");

        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키"));

        verify(embeddingGenerator, times(2)).embed(anyString(), any());
        assertThat(row(1L)).containsEntry("model", "new-model");
    }

    @Test
    @DisplayName("1,500자를 넘는 텍스트는 앞 1,500자만 임베딩하고, 빈 텍스트는 아무것도 하지 않는다")
    void 긴_텍스트와_빈_텍스트() {
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "가".repeat(2000)));
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 2L, "   "));

        verify(embeddingGenerator).embed("가".repeat(1500), EmbeddingTask.DOCUMENT);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM embeddings", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Gemini 호출이 실패하면 오류를 그대로 던지고 아무것도 저장하지 않는다")
    void 호출_실패() {
        when(embeddingGenerator.embed(anyString(), any()))
                .thenThrow(new BusinessException(EmbeddingErrorCode.EMBEDDING_RATE_LIMITED));

        assertThatThrownBy(() -> embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(EmbeddingErrorCode.EMBEDDING_RATE_LIMITED);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM embeddings", Long.class)).isZero();
        assertThat(vectorStore.get(TARGET, 1L)).isNull();
    }

    @Test
    @DisplayName("지우면 행과 벡터가 함께 지워지고, 없는 대상을 지워도 오류가 없다")
    void 삭제() {
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키"));

        embeddingService.delete(TARGET, 1L);
        embeddingService.delete(TARGET, 99L);

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM embeddings", Long.class)).isZero();
        assertThat(vectorStore.get(TARGET, 1L)).isNull();
    }

    @Test
    @DisplayName("검색은 질문용(QUERY)으로 임베딩해 같은 대상 종류에서 가까운 순으로 limit개를 준다. 빈 질문은 빈 목록")
    void 검색() {
        when(embeddingGenerator.embed(eq("럭키"), any())).thenReturn(new float[] {1, 0, 0});
        when(embeddingGenerator.embed(eq("비키"), any())).thenReturn(new float[] {0.6f, 0.8f, 0});
        when(embeddingGenerator.embed(eq("엉뚱"), any())).thenReturn(new float[] {0, 0, 1});
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "럭키"));
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 2L, "비키"));
        embeddingService.save(new SaveEmbeddingCommand(TARGET, 3L, "엉뚱"));
        embeddingService.save(new SaveEmbeddingCommand("items", 1L, "럭키"));
        when(embeddingGenerator.embed(eq("럭키비키 뜻"), eq(EmbeddingTask.QUERY))).thenReturn(new float[] {1, 0.1f, 0});

        List<EmbeddingMatch> matches = embeddingService.search(TARGET, "럭키비키 뜻", 2);

        assertThat(matches).extracting(EmbeddingMatch::targetId).containsExactly(1L, 2L);
        assertThat(matches.get(0).similarity()).isGreaterThan(matches.get(1).similarity());
        assertThat(embeddingService.search(TARGET, " ", 2)).isEmpty();
    }

    @Test
    @DisplayName("API 키가 없으면 AI 기능이 꺼진 것으로 보고 저장은 건너뛰고 검색은 EMBEDDING_DISABLED")
    void 키가_없으면_꺼짐() {
        when(embeddingGenerator.isConfigured()).thenReturn(false);

        embeddingService.save(new SaveEmbeddingCommand(TARGET, 1L, "단어: 럭키비키"));

        assertThat(embeddingService.isEnabled()).isFalse();
        verify(embeddingGenerator, never()).embed(anyString(), any());
        assertThatThrownBy(() -> embeddingService.search(TARGET, "럭키비키", 5))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(EmbeddingErrorCode.EMBEDDING_DISABLED);
    }
}
