package com.trendizm.backend.chat.adapter.in.web;

import com.trendizm.backend.chat.application.dto.ChatConversationMessagesResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationsResponse;
import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.global.response.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 챗봇 대화. 모든 요청에 로그인이 필요하고(auth/adapter/out/security/SecurityConfig), 본인 대화만 다룬다.
 * 남의 대화와 없는 대화는 둘 다 404 CHAT_CONVERSATION_NOT_FOUND다.
 */
@RestController
@RequestMapping("/api/chat/conversations")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    /** 내 대화 목록 (마지막 메시지 최신순) */
    @GetMapping
    public PageResponse<ChatConversationsResponse> getConversations(
            @AuthenticationPrincipal(expression = "id") Long userId,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 50, message = "size는 50 이하여야 합니다.") int size) {
        return chatService.getConversations(userId, page, size);
    }

    /**
     * 대화의 메시지와 답변 근거. 최근 것부터 size개씩 끊어 주고, 한 묶음 안은 쓴 순서대로다.
     * 이전 메시지는 응답의 hasMore가 true일 때 첫 메시지 id를 before로 넘겨 받는다.
     * 예: GET /api/chat/conversations/3/messages → GET /api/chat/conversations/3/messages?before=120
     */
    @GetMapping("/{conversationId}/messages")
    public ChatConversationMessagesResponse getMessages(
            @AuthenticationPrincipal(expression = "id") Long userId,
            @PathVariable Long conversationId,
            @RequestParam(required = false) @Min(value = 1, message = "before는 1 이상이어야 합니다.") Long before,
            @RequestParam(defaultValue = "50")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return chatService.getMessages(userId, conversationId, before, size);
    }

    /** 내 대화를 메시지·근거와 함께 모두 지운다(대화 비우기). 대화가 없어도 204다 */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAllConversations(@AuthenticationPrincipal(expression = "id") Long userId) {
        chatService.deleteAllConversations(userId);
    }

    /** 대화를 메시지·근거와 함께 바로 지운다 */
    @DeleteMapping("/{conversationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteConversation(@AuthenticationPrincipal(expression = "id") Long userId,
                                   @PathVariable Long conversationId) {
        chatService.deleteConversation(userId, conversationId);
    }
}
