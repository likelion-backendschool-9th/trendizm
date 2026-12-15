package com.trendizm.backend.embedding.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.trendizm.backend.embedding.application.exception.EmbeddingErrorCode;
import com.trendizm.backend.embedding.domain.enums.EmbeddingTask;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** 실제 Gemini에 접속하지 않고 MockRestServiceServer로 요청·응답을 확인한다 */
class GeminiEmbeddingGeneratorTest {

    private static final String BASE_URL = "https://gemini.test";
    private static final String URL = BASE_URL + "/v1beta/models/gemini-embedding-001:embedContent";

    private MockRestServiceServer server;

    private GeminiEmbeddingGenerator generator(String apiKey, int dimensions) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new GeminiEmbeddingGenerator(builder, apiKey, "gemini-embedding-001", dimensions, BASE_URL);
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(code);
    }

    @Test
    @DisplayName("키는 URL이 아니라 x-goog-api-key 헤더로 보내고, 용도(taskType)와 차원을 요청에 담아 벡터를 받는다")
    void 임베딩_요청() {
        GeminiEmbeddingGenerator generator = generator("test-key", 3);
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andExpect(content().json("""
                        {"content":{"parts":[{"text":"럭키비키 뜻"}]},"taskType":"RETRIEVAL_QUERY","outputDimensionality":3}
                        """))
                .andRespond(withSuccess("{\"embedding\":{\"values\":[0.1,0.2,0.3]}}", MediaType.APPLICATION_JSON));

        float[] vector = generator.embed("럭키비키 뜻", EmbeddingTask.QUERY);

        assertThat(vector).containsExactly(0.1f, 0.2f, 0.3f);
        assertThat(generator.isConfigured()).isTrue();
        assertThat(generator.model()).isEqualTo("gemini-embedding-001");
        server.verify();
    }

    @Test
    @DisplayName("저장할 글은 RETRIEVAL_DOCUMENT로 보낸다")
    void 문서_용도() {
        GeminiEmbeddingGenerator generator = generator("test-key", 2);
        server.expect(requestTo(URL))
                .andExpect(content().json("{\"taskType\":\"RETRIEVAL_DOCUMENT\"}"))
                .andRespond(withSuccess("{\"embedding\":{\"values\":[1,0]}}", MediaType.APPLICATION_JSON));

        assertThat(generator.embed("단어: 럭키비키", EmbeddingTask.DOCUMENT)).containsExactly(1f, 0f);
    }

    @Test
    @DisplayName("429는 EMBEDDING_RATE_LIMITED, 그 밖의 오류 응답과 길이가 다른 벡터는 EMBEDDING_FAILED")
    void 오류_응답() {
        GeminiEmbeddingGenerator generator = generator("test-key", 3);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(URL)).andRespond(withServerError());
        server.expect(requestTo(URL))
                .andRespond(withSuccess("{\"embedding\":{\"values\":[0.1,0.2]}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertError(() -> generator.embed("a", EmbeddingTask.QUERY), EmbeddingErrorCode.EMBEDDING_RATE_LIMITED);
        assertError(() -> generator.embed("a", EmbeddingTask.QUERY), EmbeddingErrorCode.EMBEDDING_FAILED);
        assertError(() -> generator.embed("a", EmbeddingTask.QUERY), EmbeddingErrorCode.EMBEDDING_FAILED);
        assertError(() -> generator.embed("a", EmbeddingTask.QUERY), EmbeddingErrorCode.EMBEDDING_FAILED);
    }

    @Test
    @DisplayName("키가 비어 있으면 설정되지 않은 것으로 보고, 호출하면 요청을 보내지 않고 EMBEDDING_DISABLED")
    void 키_없음() {
        GeminiEmbeddingGenerator generator = generator("  ", 3);

        assertThat(generator.isConfigured()).isFalse();
        assertError(() -> generator.embed("a", EmbeddingTask.QUERY), EmbeddingErrorCode.EMBEDDING_DISABLED);
        server.verify();
    }
}
