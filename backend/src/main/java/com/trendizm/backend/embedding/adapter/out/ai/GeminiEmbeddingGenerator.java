package com.trendizm.backend.embedding.adapter.out.ai;

import com.trendizm.backend.embedding.application.exception.EmbeddingErrorCode;
import com.trendizm.backend.embedding.application.port.out.external.EmbeddingGenerator;
import com.trendizm.backend.embedding.domain.enums.EmbeddingTask;
import com.trendizm.backend.global.error.BusinessException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Gemini 임베딩 API(models/{model}:embedContent)로 텍스트를 벡터로 바꾼다.
 * - API 키는 URL이 아니라 x-goog-api-key 헤더로 보낸다(접속 로그·오류 메시지에 키가 남지 않게).
 * - outputDimensionality로 차원을 줄여(기본 768) 저장 공간과 검색 비용을 줄인다. 응답 길이가 다르면 실패로 본다.
 * - 키는 trendizm.gemini.api-key(운영: 환경 변수 TRENDIZM_GEMINI_API_KEY)나 루트 .env의 GEMINI_API_KEY에서 읽는다.
 */
@Slf4j
@Component
public class GeminiEmbeddingGenerator implements EmbeddingGenerator {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);

    private final RestClient restClient;
    private final String apiKey;
    private final String model;
    private final int dimensions;

    @Autowired
    public GeminiEmbeddingGenerator(
            @Value("${trendizm.gemini.api-key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${trendizm.gemini.embedding-model:gemini-embedding-001}") String model,
            @Value("${trendizm.embedding.dimensions:768}") int dimensions,
            @Value("${trendizm.gemini.base-url:https://generativelanguage.googleapis.com}") String baseUrl) {
        this(RestClient.builder().requestFactory(requestFactory()), apiKey, model, dimensions, baseUrl);
    }

    /** 테스트에서 MockRestServiceServer를 붙인 builder를 넘긴다 */
    GeminiEmbeddingGenerator(RestClient.Builder builder, String apiKey, String model, int dimensions, String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.model = model;
        this.dimensions = dimensions;
    }

    private static JdkClientHttpRequestFactory requestFactory() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public float[] embed(String text, EmbeddingTask task) {
        if (!isConfigured()) {
            throw new BusinessException(EmbeddingErrorCode.EMBEDDING_DISABLED);
        }
        EmbedRequest request = new EmbedRequest(new Content(List.of(new Part(text))), taskType(task), dimensions);
        EmbedResponse response;
        try {
            response = restClient.post()
                    .uri("/v1beta/models/{model}:embedContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(EmbedResponse.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)) {
                log.warn("Gemini 임베딩 한도 초과 model={}", model);
                throw new BusinessException(EmbeddingErrorCode.EMBEDDING_RATE_LIMITED);
            }
            log.warn("Gemini 임베딩 실패 model={} status={}", model, e.getStatusCode().value());
            throw new BusinessException(EmbeddingErrorCode.EMBEDDING_FAILED);
        } catch (RestClientException e) {
            log.warn("Gemini 임베딩 연결 실패 model={}: {}", model, e.getMessage());
            throw new BusinessException(EmbeddingErrorCode.EMBEDDING_FAILED);
        }
        float[] values = response == null || response.embedding() == null ? null : response.embedding().values();
        if (values == null || values.length != dimensions) {
            log.warn("Gemini 임베딩 응답 길이가 다름 model={} expected={} actual={}",
                    model, dimensions, values == null ? null : values.length);
            throw new BusinessException(EmbeddingErrorCode.EMBEDDING_FAILED);
        }
        return values;
    }

    private static String taskType(EmbeddingTask task) {
        return switch (task) {
            case DOCUMENT -> "RETRIEVAL_DOCUMENT";
            case QUERY -> "RETRIEVAL_QUERY";
        };
    }

    record EmbedRequest(Content content, String taskType, int outputDimensionality) {
    }

    record Content(List<Part> parts) {
    }

    record Part(String text) {
    }

    record EmbedResponse(Values embedding) {
    }

    record Values(float[] values) {
    }
}
