package com.trendizm.backend.chat.application.port;

import com.trendizm.backend.chat.application.dto.ChatMessageCancelResponse;
import com.trendizm.backend.chat.application.dto.ChatQuotaResponse;
import com.trendizm.backend.chat.application.dto.command.AskQuestionCommand;

/** 질문을 받아 등록된 밈 문서를 근거로 답변을 만든다(RAG) (in 포트) */
public interface ChatAnswerService {

    /**
     * 질문을 받고 바로 돌아온다. 답변은 다른 스레드에서 만들어 listener로 보내고, 끝까지 만들었을 때만 질문·답변·근거를 저장한다.
     * 시작할 수 없으면 listener를 부르지 않고 예외를 던진다:
     * AI 기능이 꺼져 있으면 CHAT_DISABLED, 없거나 남의 대화면 CHAT_CONVERSATION_NOT_FOUND,
     * 이 회원의 다른 답변을 만드는 중이면 CHAT_ANSWER_IN_PROGRESS, 하루 질문 수를 다 썼으면 CHAT_DAILY_LIMIT_EXCEEDED,
     * 서버 전체 하루 AI 호출 수를 다 썼으면 CHAT_SERVICE_LIMIT_EXCEEDED, 서버 전체에서 동시에 만드는 답변이 너무 많으면 CHAT_BUSY
     */
    void ask(AskQuestionCommand command, ChatAnswerListener listener);

    /**
     * 만들고 있는 답변을 정지한다. 취소되면 저장하지 않고 listener에 CHAT_ANSWER_CANCELED를 보낸다.
     * 이미 저장하기 시작했으면 canceled=false이고 답변은 그대로 끝난다. 질문 수는 돌려주지 않는다
     */
    ChatMessageCancelResponse cancel(Long userId, String requestId);

    /** AI를 쓸 수 있는지와 오늘 남은 질문 수. 한국 시간 자정에 다시 채워진다 */
    ChatQuotaResponse getQuota(Long userId);

    /**
     * 다른 기능(AI 판단 보조)이 답변 모델(Flash Lite)을 부르기 전에 서버 전체 하루 호출 수를 calls만큼 미리 쓴다.
     * 챗봇과 같은 상한(trendizm.chat.global-daily-limit)을 함께 써서 Gemini 하루 한도를 넘지 않게 한다. 다 썼으면 쓰지 않고 false
     */
    boolean reserveServiceCalls(int calls);

    /** 미리 썼지만 부르지 않은 호출 수를 돌려준다. 0 아래로는 내려가지 않는다 */
    void refundServiceCalls(int calls);
}
