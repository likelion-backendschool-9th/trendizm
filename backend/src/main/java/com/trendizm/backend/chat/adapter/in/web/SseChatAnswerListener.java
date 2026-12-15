package com.trendizm.backend.chat.adapter.in.web;

import com.trendizm.backend.chat.application.dto.ChatAnswerResponse;
import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.port.ChatAnswerListener;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.global.error.ErrorResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 답변을 SSE 이벤트로 보낸다. 답변 조각은 줄바꿈이 있어도 깨지지 않게 JSON({ "text": ... })으로 감싼다.
 * 브라우저가 연결을 끊으면 보내다가 실패하고, 그때 onDelta가 false를 돌려줘 답변 만들기를 멈춘다.
 */
@RequiredArgsConstructor
class SseChatAnswerListener implements ChatAnswerListener {

    private final SseEmitter emitter;

    @Override
    public void onSources(List<ChatAnswerSourceResponse> sources) {
        send("sources", new Sources(sources));
    }

    @Override
    public boolean onDelta(String text) {
        return send("delta", new Delta(text));
    }

    @Override
    public void onDone(ChatAnswerResponse result) {
        send("done", result);
        emitter.complete();
    }

    /** 이미 200으로 응답을 시작해서 상태 코드를 바꿀 수 없다. 다른 실패 응답과 같은 { code, message }를 이벤트로 보낸다 */
    @Override
    public void onError(ErrorCode errorCode) {
        send("error", ErrorResponse.of(errorCode));
        emitter.complete();
    }

    private boolean send(String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
            return true;
        } catch (IOException | IllegalStateException e) {
            return false;
        }
    }

    record Sources(List<ChatAnswerSourceResponse> sources) {
    }

    record Delta(String text) {
    }
}
