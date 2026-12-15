package com.trendizm.backend.embedding.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.embedding.application.dto.command.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.exception.EmbeddingErrorCode;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.embedding.application.port.out.external.EmbeddingGenerator;
import com.trendizm.backend.global.error.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 기본 설정(trendizm.ai.enabled=false). API 키가 있어도 스위치를 켜지 않으면 Gemini를 부르지 않는다 */
@SpringBootTest
class EmbeddingDisabledTest {

    @Autowired
    private EmbeddingService embeddingService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private EmbeddingGenerator embeddingGenerator;

    @Test
    @DisplayName("스위치가 꺼져 있으면 키가 있어도 저장은 아무것도 하지 않고, 검색은 EMBEDDING_DISABLED")
    void 기본은_꺼짐() {
        when(embeddingGenerator.isConfigured()).thenReturn(true);

        embeddingService.save(new SaveEmbeddingCommand("memes", 1L, "단어: 럭키비키"));

        assertThat(embeddingService.isEnabled()).isFalse();
        verify(embeddingGenerator, never()).embed(anyString(), any());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM embeddings", Long.class)).isZero();
        assertThatThrownBy(() -> embeddingService.search("memes", "럭키비키", 5))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(EmbeddingErrorCode.EMBEDDING_DISABLED);
    }
}
