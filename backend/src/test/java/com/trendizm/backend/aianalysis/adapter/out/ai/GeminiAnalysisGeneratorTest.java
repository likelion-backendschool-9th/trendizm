package com.trendizm.backend.aianalysis.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.trendizm.backend.aianalysis.application.exception.AiAnalysisErrorCode;
import com.trendizm.backend.aianalysis.application.port.out.external.AnalysisVerdict;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** 실제 Gemini에 접속하지 않고 MockRestServiceServer로 요청·응답을 확인한다 */
class GeminiAnalysisGeneratorTest {

    private static final String BASE_URL = "https://gemini.test";
    private static final String URL = BASE_URL + "/v1beta/models/flash-lite:generateContent";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private MockRestServiceServer server;

    private GeminiAnalysisGenerator generator(String apiKey, boolean enabled) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new GeminiAnalysisGenerator(builder, apiKey, "flash-lite", enabled, BASE_URL);
    }

    /** 모델이 JSON 글(text)로 답한 응답 */
    private static String answer(String text, String finishReason) {
        return JSON.writeValueAsString(Map.of("candidates", List.of(Map.of(
                "content", Map.of("parts", List.of(Map.of("text", text))),
                "finishReason", finishReason,
                "safetyRatings", List.of(Map.of("category", "HARM_CATEGORY_HATE_SPEECH", "probability", "LOW"))))));
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(code);
    }

    @Test
    @DisplayName("키는 헤더로 보내고, 지시문·<문서>로 감싼 문서 글·JSON 응답 형식을 담아 결과를 받는다")
    void 검토_요청() {
        GeminiAnalysisGenerator generator = generator("test-key", true);
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("<문서>\n단어: 럭키비키\n</문서>"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value(GeminiAnalysisGenerator.INSTRUCTION))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.reason.enum[5]").value("none"))
                .andRespond(withSuccess(answer("{\"flagged\":true,\"reason\":\"hate\",\"explanation\":\"비하 표현\"}", "STOP"),
                        MediaType.APPLICATION_JSON));

        AnalysisVerdict verdict = generator.analyze("단어: 럭키비키");

        assertThat(verdict.flagged()).isTrue();
        assertThat(verdict.reason()).isEqualTo("hate");
        assertThat(verdict.explanation()).isEqualTo("비하 표현");
        assertThat(verdict.safety()).contains("HARM_CATEGORY_HATE_SPEECH");
        server.verify();
    }

    @Test
    @DisplayName("문제없으면 이유·설명을 비운다. 표시했는데 이유가 none이면 기타로 본다")
    void 문제없음과_이유_없음() {
        GeminiAnalysisGenerator generator = generator("k", true);

        AnalysisVerdict ok = generator.readVerdict(answer("{\"flagged\":false,\"reason\":\"none\",\"explanation\":\"\"}", "STOP"));
        AnalysisVerdict noReason = generator.readVerdict(answer("{\"flagged\":true,\"reason\":\"none\",\"explanation\":\"이상함\"}", "STOP"));

        assertThat(ok.flagged()).isFalse();
        assertThat(ok.reason()).isNull();
        assertThat(ok.explanation()).isNull();
        assertThat(noReason.reason()).isEqualTo("etc");
    }

    @Test
    @DisplayName("안전 정책으로 막히면 예외가 아니라 표시된 결과다. 이유는 가장 높게 나온 안전 분류(MEDIUM 이상)로 정하고, 낮으면 기타")
    void 막힌_응답() {
        GeminiAnalysisGenerator generator = generator("k", true);
        String promptBlocked = JSON.writeValueAsString(Map.of("promptFeedback", Map.of("blockReason", "SAFETY",
                "safetyRatings", List.of(
                        Map.of("category", "HARM_CATEGORY_HARASSMENT", "probability", "LOW"),
                        Map.of("category", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "probability", "HIGH")))));
        String answerBlocked = JSON.writeValueAsString(Map.of("candidates", List.of(Map.of("finishReason", "SAFETY",
                "safetyRatings", List.of(Map.of("category", "HARM_CATEGORY_HATE_SPEECH", "probability", "MEDIUM"))))));

        AnalysisVerdict byPrompt = generator.readVerdict(promptBlocked);
        AnalysisVerdict byAnswer = generator.readVerdict(answerBlocked);

        assertThat(byPrompt.flagged()).isTrue();
        assertThat(byPrompt.reason()).isEqualTo("sexual");
        assertThat(byPrompt.explanation()).contains("안전 기준");
        assertThat(byAnswer.reason()).isEqualTo("hate");

        // 가장 높은 등급도 MEDIUM보다 낮으면 분류를 믿기 어려워 기타로 둔다
        String lowBlocked = JSON.writeValueAsString(Map.of("promptFeedback", Map.of("blockReason", "OTHER",
                "safetyRatings", List.of(Map.of("category", "HARM_CATEGORY_HATE_SPEECH", "probability", "NEGLIGIBLE"),
                        Map.of("category", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "probability", "LOW")))));
        assertThat(generator.readVerdict(lowBlocked).reason()).isEqualTo("etc");
    }

    @Test
    @DisplayName("429는 AI_ANALYSIS_RATE_LIMITED, 그 밖의 오류와 읽을 수 없는 응답은 AI_ANALYSIS_FAILED, 꺼져 있으면 AI_ANALYSIS_DISABLED")
    void 실패() {
        GeminiAnalysisGenerator limited = generator("k", true);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertError(() -> limited.analyze("글"), AiAnalysisErrorCode.AI_ANALYSIS_RATE_LIMITED);

        GeminiAnalysisGenerator broken = generator("k", true);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertError(() -> broken.analyze("글"), AiAnalysisErrorCode.AI_ANALYSIS_FAILED);

        assertError(() -> broken.readVerdict(answer("JSON이 아님", "STOP")), AiAnalysisErrorCode.AI_ANALYSIS_FAILED);
        assertError(() -> broken.readVerdict(answer("{\"reason\":\"hate\"}", "STOP")), AiAnalysisErrorCode.AI_ANALYSIS_FAILED);

        assertThat(generator("", true).isEnabled()).isFalse();
        assertThat(generator("k", false).isEnabled()).isFalse();
        assertError(() -> generator("k", false).analyze("글"), AiAnalysisErrorCode.AI_ANALYSIS_DISABLED);
    }
}
