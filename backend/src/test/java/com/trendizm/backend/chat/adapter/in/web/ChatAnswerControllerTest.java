package com.trendizm.backend.chat.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.chat.application.dto.ChatAnswerResponse;
import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.dto.ChatMessageCancelResponse;
import com.trendizm.backend.chat.application.dto.ChatQuotaResponse;
import com.trendizm.backend.chat.application.dto.command.AskQuestionCommand;
import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.ChatAnswerListener;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import com.trendizm.backend.global.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(ChatAnswerController.class)
@Import(SecurityConfig.class)
class ChatAnswerControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());

    private static final String REQUEST_ID = "0123456789abcdef0123456789abcdef";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatAnswerService chatAnswerService;

    private static MockHttpServletRequestBuilder ask(String body) {
        return post("/api/chat/messages").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("답변을 sources → delta → done 이벤트로 보낸다. 질문은 앞뒤 공백을 지우고, 모아 두지 말라는 헤더를 붙인다")
    void 답변() throws Exception {
        willAnswer(invocation -> {
            ChatAnswerListener listener = invocation.getArgument(1);
            listener.onSources(List.of(new ChatAnswerSourceResponse("memes", 10L, 0.8, "럭키비키", null, "https://youtu.be/1", false)));
            listener.onDelta("첫 줄\n둘째 줄");
            listener.onDone(new ChatAnswerResponse(3L, "제목", 5L, 6L, true));
            return null;
        }).given(chatAnswerService).ask(eq(new AskQuestionCommand(7L, 3L, "그거 뭐야?", REQUEST_ID)), any());

        String events = mockMvc.perform(ask("{\"conversationId\":3,\"question\":\"  그거 뭐야? \",\"requestId\":\"" + REQUEST_ID + "\"}").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andExpect(header().string("Cache-Control", containsString("no-transform")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(events)
                .startsWith("event:sources\ndata:{\"sources\":[{")
                .contains("event:delta\ndata:{\"text\":\"첫 줄\\n둘째 줄\"}\n\n")
                .contains("event:done\ndata:{\"conversationId\":3,");
    }

    @Test
    @DisplayName("답변 정지는 취소됐는지 알려 준다. requestId 형식이 틀리면 400, 로그인하지 않으면 401")
    void 정지() throws Exception {
        given(chatAnswerService.cancel(7L, REQUEST_ID)).willReturn(new ChatMessageCancelResponse(true));

        mockMvc.perform(post("/api/chat/messages/{requestId}/cancel", REQUEST_ID).with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canceled").value(true));
        mockMvc.perform(post("/api/chat/messages/{requestId}/cancel", "abc").with(user(LOGIN_USER)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(ask("{\"question\":\"질문\",\"requestId\":\"abc\"}").with(user(LOGIN_USER)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/chat/messages/{requestId}/cancel", REQUEST_ID))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("시작한 뒤의 실패는 error 이벤트로 code와 message를 보낸다")
    void 답변_중_실패() throws Exception {
        willAnswer(invocation -> {
            invocation.<ChatAnswerListener>getArgument(1).onError(ChatErrorCode.CHAT_ANSWER_FAILED);
            return null;
        }).given(chatAnswerService).ask(any(), any());

        mockMvc.perform(ask("{\"question\":\"질문\"}").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(content().string(startsWith("event:error\ndata:{\"code\":\"CHAT_ANSWER_FAILED\"")));
    }

    @Test
    @DisplayName("시작하기 전의 실패는 SSE가 아니라 상태 코드와 JSON이다")
    void 시작_전_실패() throws Exception {
        for (ChatErrorCode code : new ChatErrorCode[] {ChatErrorCode.CHAT_ANSWER_IN_PROGRESS,
                ChatErrorCode.CHAT_DAILY_LIMIT_EXCEEDED, ChatErrorCode.CHAT_DISABLED}) {
            willThrow(new BusinessException(code)).given(chatAnswerService).ask(any(), any());

            mockMvc.perform(ask("{\"question\":\"질문\"}").with(user(LOGIN_USER)))
                    .andExpect(status().is(code.status().value()))
                    .andExpect(jsonPath("$.code").value(code.name()));
        }
    }

    @Test
    @DisplayName("Accept가 text/event-stream뿐이어도 시작하기 전의 실패는 상태 코드와 JSON이다")
    void 시작_전_실패_SSE만_받는_요청() throws Exception {
        willThrow(new BusinessException(ChatErrorCode.CHAT_ANSWER_IN_PROGRESS)).given(chatAnswerService).ask(any(), any());

        // ask()가 넣은 Accept에 더해지지 않게 요청을 새로 만든다
        for (String[] expected : new String[][] {
                {"{\"question\":\"질문\"}", "409", "CHAT_ANSWER_IN_PROGRESS"},
                {"{}", "400", "INVALID_INPUT"},
                {"{깨진 JSON", "400", "INVALID_INPUT"}}) {
            mockMvc.perform(post("/api/chat/messages").contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.TEXT_EVENT_STREAM).content(expected[0]).with(user(LOGIN_USER)))
                    .andExpect(status().is(Integer.parseInt(expected[1])))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.code").value(expected[2]));
        }
    }

    @Test
    @DisplayName("질문이 없거나 안 보이는 글자뿐이거나 500자를 넘거나 제어 문자가 있으면 400 INVALID_INPUT이다")
    void 잘못된_질문() throws Exception {
        for (String body : new String[] {
                "{}",
                "{\"question\":\" \\u200B\\u3000 \"}",
                "{\"question\":\"" + "가".repeat(501) + "\"}",
                "{\"question\":\"럭키\\u0000비키\"}",
                "{\"conversationId\":0,\"question\":\"질문\"}"}) {
            mockMvc.perform(ask(body).with(user(LOGIN_USER)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(chatAnswerService);
    }

    @Test
    @DisplayName("오늘 남은 질문 수를 받는다")
    void 남은_질문_수() throws Exception {
        given(chatAnswerService.getQuota(7L)).willReturn(new ChatQuotaResponse(true, 30, 17));

        mockMvc.perform(get("/api/chat/quota").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.limit").value(30))
                .andExpect(jsonPath("$.remaining").value(17));
    }

    @Test
    @DisplayName("로그인하지 않으면 401이다")
    void 비로그인() throws Exception {
        mockMvc.perform(ask("{\"question\":\"질문\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/chat/quota")).andExpect(status().isUnauthorized());
        verifyNoInteractions(chatAnswerService);
    }
}
