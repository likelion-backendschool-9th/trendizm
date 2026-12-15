package com.trendizm.backend.chat.application.port;

import com.trendizm.backend.chat.application.dto.ChatConversationMessagesResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationsResponse;
import com.trendizm.backend.global.response.PageResponse;

/**
 * AI 챗봇 대화 (in 포트). 모든 기능은 회원 본인의 대화만 다룬다.
 * 남의 대화와 없는 대화는 구별하지 않고 CHAT_CONVERSATION_NOT_FOUND(404)다(존재 여부도 숨김).
 */
public interface ChatService {

    /** 내 대화 목록. 마지막 메시지 시각 최신순 */
    PageResponse<ChatConversationsResponse> getConversations(Long userId, int page, int size);

    /**
     * 대화 메시지를 최근 것부터 size개씩 끊어서, 답변에는 근거 문서를 붙여서 준다(그사이 숨긴 문서는 뺀다).
     * beforeId가 null이면 가장 최근 메시지부터, 아니면 그 id보다 먼저 쓴 메시지부터다.
     * 대화가 길어져도 응답이 무거워지지 않게 한 번에 전체를 주지 않는다
     */
    ChatConversationMessagesResponse getMessages(Long userId, Long conversationId, Long beforeId, int size);

    /** 대화를 메시지·근거와 함께 바로 지운다(복구 없음) */
    void deleteConversation(Long userId, Long conversationId);

    /** 회원의 대화를 메시지·근거와 함께 모두 지운다. 대화가 없으면 아무것도 하지 않는다. 회원이 대화를 비울 때와 탈퇴 회원을 익명화할 때 부른다 */
    void deleteAllConversations(Long userId);
}
