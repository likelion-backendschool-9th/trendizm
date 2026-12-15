package com.trendizm.backend.chat.application.port.in;

import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationMessagesResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationsResponse;
import com.trendizm.backend.chat.application.dto.ChatMessageResponse;
import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.chat.application.port.out.ChatConversationRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageSourceRepository;
import com.trendizm.backend.chat.domain.entity.ChatConversation;
import com.trendizm.backend.chat.domain.entity.ChatMessage;
import com.trendizm.backend.chat.domain.entity.ChatMessageSource;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceLinkResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import com.trendizm.backend.lookup.application.port.MemeSourceService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatServiceImpl implements ChatService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatMessageSourceRepository sourceRepository;
    /** 다른 도메인은 in 포트로만 부른다 */
    private final MemeSourceService memeSourceService;

    @Override
    public PageResponse<ChatConversationsResponse> getConversations(Long userId, int page, int size) {
        return PageResponse.from(
                conversationRepository.findByUserIdOrderByLastMessageAtDescIdDesc(userId, PageRequest.of(page, size)),
                ChatConversationsResponse::from);
    }

    /**
     * 한 개 더(size + 1) 읽어서 더 먼저 쓴 메시지가 있는지(hasMore) 안다. count 쿼리를 따로 내지 않는다.
     * 근거는 메시지마다 조회하지 않고, 이번 묶음의 답변 근거를 쿼리 하나로 모아 메시지에 나눠 붙인다.
     * 근거 문서의 단어도 한 번에 묻고, 답변한 뒤에 숨긴 문서는 뺀다
     */
    @Override
    public ChatConversationMessagesResponse getMessages(Long userId, Long conversationId, Long beforeId, int size) {
        ChatConversation conversation = findOwn(userId, conversationId);
        List<ChatMessage> newestFirst = messageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(
                conversation.getId(), beforeId == null ? Long.MAX_VALUE : beforeId, PageRequest.of(0, size + 1));
        boolean hasMore = newestFirst.size() > size;
        List<ChatMessage> messages = new ArrayList<>(newestFirst.subList(0, Math.min(size, newestFirst.size())));
        Collections.reverse(messages);
        return new ChatConversationMessagesResponse(withSources(messages), hasMore);
    }

    private List<ChatMessageResponse> withSources(List<ChatMessage> messages) {
        if (messages.isEmpty()) {
            return List.of();
        }
        List<ChatMessageSource> sources = sourceRepository
                .findByMessageIdIn(messages.stream().map(ChatMessage::getId).toList()).stream()
                .filter(source -> MemeSourceResponse.TARGET.equals(source.getTarget()))
                .toList();
        Map<Long, MemeSourceLinkResponse> links = memeSourceService
                .getLinks(sources.stream().map(ChatMessageSource::getTargetId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(MemeSourceLinkResponse::id, Function.identity()));
        Map<Long, List<ChatAnswerSourceResponse>> sourcesByMessage = sources.stream()
                .filter(source -> links.containsKey(source.getTargetId()))
                .sorted(Comparator.comparingDouble(ChatMessageSource::getSimilarity).reversed()
                        .thenComparing(ChatMessageSource::getId))
                .collect(Collectors.groupingBy(ChatMessageSource::getMessageId,
                        Collectors.mapping(
                        source -> ChatAnswerSourceResponse.of(links.get(source.getTargetId()), source.getSimilarity()),
                        Collectors.toList())));
        return messages.stream()
                .map(message -> ChatMessageResponse.from(message)
                        .withSources(sourcesByMessage.getOrDefault(message.getId(), List.of())))
                .toList();
    }

    /**
     * 대화를 먼저 조건부 쿼리로 지우고(본인 대화일 때만), 지웠을 때만 근거·메시지를 대화 단위 쿼리 하나씩으로 지운다.
     * 같은 대화를 동시에 두 번 지우면 먼저 지운 쪽만 1행이고, 늦은 쪽은 0행이라 404로 끝난다(500이 나지 않게).
     * 지운 행이 0이면 남의 대화·없는 대화·이미 지운 대화를 구별하지 않는다
     */
    @Override
    @Transactional
    public void deleteConversation(Long userId, Long conversationId) {
        if (conversationRepository.deleteByIdAndUserId(conversationId, userId) == 0) {
            throw new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        sourceRepository.deleteByConversationId(conversationId);
        messageRepository.deleteByConversationId(conversationId);
    }

    @Override
    @Transactional
    public void deleteAllConversations(Long userId) {
        sourceRepository.deleteByUserId(userId);
        messageRepository.deleteByUserId(userId);
        conversationRepository.deleteByUserId(userId);
    }

    private ChatConversation findOwn(Long userId, Long conversationId) {
        return conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND));
    }
}
