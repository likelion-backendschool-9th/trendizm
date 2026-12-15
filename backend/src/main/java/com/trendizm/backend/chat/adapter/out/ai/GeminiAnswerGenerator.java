package com.trendizm.backend.chat.adapter.out.ai;

import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.out.external.AnswerGenerator;
import com.trendizm.backend.chat.application.port.out.external.ChatTurn;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gemini 생성 API(models/{model}:streamGenerateContent?alt=sse). 응답은 "data: {...}" 줄이 이어지는 SSE다.
 * - 답변과 질문 다시 쓰기가 같은 방식으로 읽는다. 다시 쓰기는 조각을 모아 한 번에 돌려준다.
 * - 마지막 조각의 finishReason이 STOP이나 MAX_TOKENS일 때만 끝까지 받은 것이다. 없이 끊기면 실패다.
 * - API 키는 URL이 아니라 x-goog-api-key 헤더로 보낸다(접속 로그·오류 메시지에 키가 남지 않게).
 * - 켜고 끄는 스위치와 키 확인은 부르는 쪽(ChatAnswerServiceImpl)이 먼저 한다. 키는 임베딩과 같은 설정을 쓴다.
 */
@Slf4j
@Component
public class GeminiAnswerGenerator implements AnswerGenerator {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    static final Duration REWRITE_TIMEOUT = Duration.ofSeconds(15);
    static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(60);

    private static final int REWRITE_MAX_TOKENS = 256;
    private static final int MAX_REWRITTEN_LENGTH = 500;

    private static final Set<String> COMPLETE = Set.of("STOP", "MAX_TOKENS");
    private static final Set<String> BLOCKED = Set.of("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII", "RECITATION");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    private final URI uri;
    private final String apiKey;
    private final String model;
    private final int maxOutputTokens;
    private final Duration answerTimeout;

    @Autowired
    public GeminiAnswerGenerator(
            @Value("${trendizm.gemini.api-key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${trendizm.gemini.chat-model:gemini-3.5-flash-lite}") String model,
            @Value("${trendizm.chat.max-output-tokens:1024}") int maxOutputTokens,
            @Value("${trendizm.gemini.base-url:https://generativelanguage.googleapis.com}") String baseUrl) {
        this(apiKey, model, maxOutputTokens, baseUrl, ANSWER_TIMEOUT);
    }

    /** 테스트에서 로컬 서버 주소와 짧은 제한 시간을 넘긴다 */
    GeminiAnswerGenerator(String apiKey, String model, int maxOutputTokens, String baseUrl, Duration answerTimeout) {
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.model = model;
        this.maxOutputTokens = maxOutputTokens;
        this.uri = URI.create(baseUrl + "/v1beta/models/" + model + ":streamGenerateContent?alt=sse");
        this.answerTimeout = answerTimeout;
    }

    @Override
    public String rewriteQuestion(List<ChatTurn> history, String question) {
        StringBuilder text = new StringBuilder();
        generate(ChatPrompt.REWRITE_INSTRUCTION, ChatPrompt.rewriteInput(history, question), REWRITE_MAX_TOKENS,
                REWRITE_TIMEOUT, part -> {
                    text.append(part);
                    return true;
                });
        String rewritten = text.toString().strip();
        return rewritten.isEmpty() || rewritten.length() > MAX_REWRITTEN_LENGTH ? question : rewritten;
    }

    @Override
    public boolean streamAnswer(List<ChatTurn> history, String question, List<MemeSourceResponse> sources,
                                Consumer<List<MemeSourceResponse>> onUsed, Predicate<String> onDelta) {
        return generate(ChatPrompt.ANSWER_INSTRUCTION, ChatPrompt.answerInput(history, question, sources),
                maxOutputTokens, answerTimeout, new UsedDocumentReader(sources, onUsed, onDelta));
    }

    /** 끝까지 받으면 true, onPart가 false를 돌려줘 멈췄으면 false */
    private boolean generate(String instruction, String input, int maxTokens, Duration timeout, Predicate<String> onPart) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(instruction, input, maxTokens)))
                .build();
        long startedAt = System.nanoTime();
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    log.warn("Gemini 답변 실패 model={} status={}", model, response.statusCode());
                    throw new BusinessException(response.statusCode() == 429
                            ? ChatErrorCode.CHAT_RATE_LIMITED : ChatErrorCode.CHAT_ANSWER_FAILED);
                }
                // HttpRequest.timeout은 응답 헤더까지만 잰다. 본문이 중간에 멈추면 영원히 기다리므로, 남은 시간이 지나면 닫는다
                long remaining = Math.max(0, timeout.toNanos() - (System.nanoTime() - startedAt));
                CompletableFuture<Void> deadline = CompletableFuture.runAsync(() -> close(body),
                        CompletableFuture.delayedExecutor(remaining, TimeUnit.NANOSECONDS));
                try {
                    return read(body, onPart);
                } finally {
                    deadline.cancel(false);
                }
            }
        } catch (IOException | JacksonException e) {
            log.warn("Gemini 답변 연결 실패 model={}: {}", model, e.toString());
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_FAILED);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_FAILED);
        }
    }

    private boolean read(InputStream body, Predicate<String> onPart) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
        String finishReason = null;
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            if (!line.startsWith("data:")) {
                continue;
            }
            JsonNode chunk = JSON.readTree(line.substring("data:".length()));
            if (chunk.has("error")) {
                log.warn("Gemini 답변 중 오류 model={} status={}", model, chunk.path("error").path("status").asString(""));
                throw new BusinessException(chunk.path("error").path("code").asInt(0) == 429
                        ? ChatErrorCode.CHAT_RATE_LIMITED : ChatErrorCode.CHAT_ANSWER_FAILED);
            }
            if (chunk.path("promptFeedback").has("blockReason")) {
                throw new BusinessException(ChatErrorCode.CHAT_ANSWER_BLOCKED);
            }
            JsonNode candidate = chunk.path("candidates").path(0);
            for (JsonNode part : candidate.path("content").path("parts")) {
                String text = part.path("text").asString("");
                // 모델의 생각 과정(thought)은 답변이 아니다
                if (!text.isEmpty() && !part.path("thought").asBoolean(false) && !onPart.test(text)) {
                    return false;
                }
            }
            finishReason = candidate.path("finishReason").asString(finishReason);
        }
        if (finishReason != null && COMPLETE.contains(finishReason)) {
            return true;
        }
        if (finishReason != null && BLOCKED.contains(finishReason)) {
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_BLOCKED);
        }
        log.warn("Gemini 답변이 끝나지 않음 model={} finishReason={}", model, finishReason);
        throw new BusinessException(ChatErrorCode.CHAT_ANSWER_FAILED);
    }

    private static String requestBody(String instruction, String input, int maxTokens) {
        return JSON.writeValueAsString(Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instruction))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", input)))),
                "generationConfig", Map.of("maxOutputTokens", maxTokens, "temperature", 0.3)));
    }

    private static void close(InputStream body) {
        try {
            body.close();
        } catch (IOException e) {
            log.debug("Gemini 응답 닫기 실패", e);
        }
    }
}
