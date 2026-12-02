package com.trendizm.backend.chat.application.port.out;

import com.trendizm.backend.chat.application.dto.ChatTurn;
import com.trendizm.backend.lookup.application.dto.MemeSource;
import java.util.List;
import java.util.function.Predicate;

/**
 * 생성 AI. 구현체는 adapter/out/ai/GeminiAnswerGenerator.
 * 실패하면 한도 초과는 CHAT_RATE_LIMITED, 안전 정책으로 막히면 CHAT_ANSWER_BLOCKED, 나머지는 CHAT_ANSWER_FAILED를 던진다
 */
public interface AnswerGenerator {

    /**
     * 이어지는 질문을 검색할 수 있는 질문으로 다시 쓴다. 예: (럭키비키 이야기 뒤) "그거 어디서 나왔어?" → "럭키비키 유래"
     * 무엇을 가리키는지 알 수 없으면 질문을 그대로 돌려준다
     */
    String rewriteQuestion(List<ChatTurn> history, String question);

    /**
     * 답변을 만들면서 조각이 올 때마다 onDelta에 넘긴다. onDelta가 false를 돌려주면 바로 멈추고 false를 돌려준다.
     * 끝까지 만들었으면 true. sources가 비었으면 AI의 일반 지식으로 답한다
     */
    boolean streamAnswer(List<ChatTurn> history, String question, List<MemeSource> sources, Predicate<String> onDelta);
}
