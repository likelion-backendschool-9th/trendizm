package com.trendizm.backend.chat.adapter.in.web;

import com.trendizm.backend.chat.adapter.in.web.dto.AskQuestionRequest;
import com.trendizm.backend.chat.application.dto.ChatMessageCancelResponse;
import com.trendizm.backend.chat.application.dto.ChatQuotaResponse;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** AI 챗봇 질문과 오늘 남은 질문 수. 로그인이 필요하다 (auth/adapter/out/security/SecurityConfig) */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatAnswerController {

    /** 답변 하나에 걸릴 수 있는 가장 긴 시간보다 길게 잡는다. 실제 제한은 답변을 만드는 쪽이 더 짧게 건다 */
    private static final Duration TIMEOUT = Duration.ofMinutes(3);

    private final ChatAnswerService chatAnswerService;

    /**
     * 질문하고 답변을 SSE로 받는다. conversationId가 없으면 새 대화다.
     * 이벤트는 sources({ sources }) → delta({ text }) 여러 번 → done(저장된 대화·메시지 id) 순서이고, 실패하면 error({ code, message })로 끝난다.
     * 시작하기 전의 실패(입력 오류, 남의 대화, 하루 제한(회원별·서버 전체), 답변 중, AI 꺼짐)는 SSE가 아니라 다른 API처럼 상태 코드와 JSON으로 온다.
     * - produces를 적지 않는다. 적으면 Accept가 application/json인 요청이 406이 된다
     * - X-Accel-Buffering: no → nginx가 응답을 모아 두지 않는다. no-transform → Next(BFF)가 압축하느라 모아 두지 않는다
     */
    @PostMapping("/messages")
    public ResponseEntity<SseEmitter> ask(@AuthenticationPrincipal(expression = "id") Long userId,
                                          @Valid @RequestBody AskQuestionRequest request) {
        SseEmitter emitter = new SseEmitter(TIMEOUT.toMillis());
        emitter.onTimeout(emitter::complete);
        chatAnswerService.ask(request.toCommand(userId), new SseChatAnswerListener(emitter));
        return ResponseEntity.ok()
                .header("X-Accel-Buffering", "no")
                .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform")
                .body(emitter);
    }

    /** 만들고 있는 답변을 정지한다. requestId는 질문할 때 보낸 값이다. 이미 저장하기 시작했으면 { "canceled": false } */
    @PostMapping("/messages/{requestId}/cancel")
    public ChatMessageCancelResponse cancel(@AuthenticationPrincipal(expression = "id") Long userId,
                                            @PathVariable
                                   @Pattern(regexp = AskQuestionRequest.REQUEST_ID, message = "requestId는 16진수 32자여야 합니다.")
                                   String requestId) {
        return chatAnswerService.cancel(userId, requestId);
    }

    /** AI를 쓸 수 있는지와 오늘 남은 질문 수 (한국 시간 자정에 다시 채워진다) */
    @GetMapping("/quota")
    public ChatQuotaResponse getQuota(@AuthenticationPrincipal(expression = "id") Long userId) {
        return chatAnswerService.getQuota(userId);
    }
}
