package com.trendizm.backend.chat.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationMessagesResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationsResponse;
import com.trendizm.backend.chat.application.dto.ChatMessageResponse;
import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChatController.class)
@Import(SecurityConfig.class)
class ChatControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());
    private static final String CONVERSATIONS = "/api/chat/conversations";
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    @Test
    @DisplayName("로그인하면 내 대화 목록을 받는다. page·size 기본값은 0·20이다")
    void 대화_목록() throws Exception {
        given(chatService.getConversations(7L, 0, 20)).willReturn(new PageResponse<>(
                List.of(new ChatConversationsResponse(3L, "럭키비키 뜻이 뭐야?", T0, T0)), 0, 20, 1, 1, false));

        mockMvc.perform(get(CONVERSATIONS).with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(3))
                .andExpect(jsonPath("$.content[0].title").value("럭키비키 뜻이 뭐야?"))
                .andExpect(jsonPath("$.content[0].userId").doesNotExist());
    }

    @Test
    @DisplayName("page가 음수이거나 size가 1~50 밖이면 400 INVALID_INPUT이고 서비스를 부르지 않는다")
    void 목록_검증() throws Exception {
        for (String query : new String[] {"?page=-1", "?page=2147483647", "?size=0", "?size=51"}) {
            mockMvc.perform(get(CONVERSATIONS + query).with(user(LOGIN_USER)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(chatService);
    }

    @Test
    @DisplayName("메시지는 역할·근거와 함께 받는다. before가 없으면 최근부터 50개, 있으면 그 이전 묶음이다")
    void 메시지() throws Exception {
        ChatConversationMessagesResponse result = new ChatConversationMessagesResponse(List.of(
                new ChatMessageResponse(1L, "user", "럭키비키 뜻이 뭐야?", false, T0, List.of()),
                new ChatMessageResponse(2L, "assistant", "긍정적으로 생각하는 말이에요.", true, T0,
                        List.of(new ChatAnswerSourceResponse("memes", 11L, 0.83, "럭키비키", "원영적 사고", "https://youtu.be/1", true)))), true);
        given(chatService.getMessages(7L, 3L, null, 50)).willReturn(result);
        given(chatService.getMessages(7L, 3L, 120L, 10)).willReturn(new ChatConversationMessagesResponse(List.of(), false));

        mockMvc.perform(get(CONVERSATIONS + "/3/messages").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[1].grounded").value(true))
                .andExpect(jsonPath("$.messages[1].sources[0].targetId").value(11))
                .andExpect(jsonPath("$.messages[1].sources[0].word").value("럭키비키"))
                .andExpect(jsonPath("$.messages[1].sources[0].warned").value(true));
        mockMvc.perform(get(CONVERSATIONS + "/3/messages?before=120&size=10").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    @DisplayName("before가 1보다 작거나 size가 1~100 밖이면 400 INVALID_INPUT이고 서비스를 부르지 않는다")
    void 메시지_검증() throws Exception {
        for (String query : new String[] {"?before=0", "?size=0", "?size=101"}) {
            mockMvc.perform(get(CONVERSATIONS + "/3/messages" + query).with(user(LOGIN_USER)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(chatService);
    }

    @Test
    @DisplayName("대화를 지우면 204다")
    void 대화_삭제() throws Exception {
        mockMvc.perform(delete(CONVERSATIONS + "/3").with(user(LOGIN_USER)))
                .andExpect(status().isNoContent());
        verify(chatService).deleteConversation(7L, 3L);
    }

    @Test
    @DisplayName("대화를 비우면 내 대화를 모두 지우고 204다")
    void 대화_비우기() throws Exception {
        mockMvc.perform(delete(CONVERSATIONS).with(user(LOGIN_USER))).andExpect(status().isNoContent());
        verify(chatService).deleteAllConversations(7L);
    }

    @Test
    @DisplayName("남의 대화나 없는 대화는 404 CHAT_CONVERSATION_NOT_FOUND다")
    void 없는_대화() throws Exception {
        given(chatService.getMessages(7L, 99L, null, 50))
                .willThrow(new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND));
        willThrow(new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND))
                .given(chatService).deleteConversation(7L, 99L);

        mockMvc.perform(get(CONVERSATIONS + "/99/messages").with(user(LOGIN_USER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_CONVERSATION_NOT_FOUND"));
        mockMvc.perform(delete(CONVERSATIONS + "/99").with(user(LOGIN_USER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_CONVERSATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("로그인하지 않으면 목록·메시지·삭제 모두 401이고 서비스를 부르지 않는다")
    void 비로그인() throws Exception {
        mockMvc.perform(get(CONVERSATIONS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(CONVERSATIONS + "/3/messages")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(CONVERSATIONS + "/3")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(CONVERSATIONS)).andExpect(status().isUnauthorized());
        verifyNoInteractions(chatService);
    }
}
