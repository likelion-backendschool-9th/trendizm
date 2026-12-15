package com.trendizm.backend.chat.application.port;

import com.trendizm.backend.chat.application.dto.ChatAnswerResponse;
import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.global.error.ErrorCode;
import java.util.List;

/**
 * 답변이 만들어지는 대로 받는 쪽(컨트롤러가 SSE로 보낸다). 순서는 onSources → onDelta 여러 번 → onDone이고,
 * 실패하면 어느 때든 onError로 끝난다. onDone과 onError 중 하나만 한 번 불린다.
 * 받는 쪽이 연결을 끊어 onDelta가 false를 돌려줬으면 둘 다 불리지 않는다.
 */
public interface ChatAnswerListener {

    /** 답변에 실제로 쓴 근거 문서(유사도 높은 순). 검색에 걸렸어도 쓰지 않은 문서는 없다. 근거가 없으면 빈 목록이다 */
    void onSources(List<ChatAnswerSourceResponse> sources);

    /** 답변 조각. 받는 쪽이 연결을 끊었으면 false를 돌려주고, 그러면 답변 만들기를 멈춘다 */
    boolean onDelta(String text);

    void onDone(ChatAnswerResponse result);

    void onError(ErrorCode errorCode);
}
