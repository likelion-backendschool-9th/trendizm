package com.trendizm.backend.embedding.application.port;

import com.trendizm.backend.embedding.application.dto.EmbeddingMatchResponse;
import com.trendizm.backend.embedding.application.dto.command.SaveEmbeddingCommand;
import java.util.List;

/**
 * AI 검색용 임베딩 (in 포트). 밈·아이템·순위 등이 글을 저장·삭제하고, 챗봇이 가까운 대상을 찾는다.
 * embedding은 다른 도메인을 부르지 않는다. 대상이 무엇인지는 모르고 target·targetId·텍스트만 안다.
 * AI 기능은 trendizm.ai.enabled(환경 변수 TRENDIZM_AI_ENABLED)가 true이고 Gemini API 키가 있을 때만 켜진다(기본 꺼짐).
 */
public interface EmbeddingService {

    /** AI 기능이 켜져 있는지. 꺼져 있으면 Gemini를 부르지 않는다 */
    boolean isEnabled();

    /**
     * 임베딩을 만들어 저장한다(없으면 만들고 있으면 바꾼다). AI 기능이 꺼져 있으면 아무것도 하지 않는다.
     * 텍스트와 모델이 저장한 것과 같으면 Gemini를 다시 부르지 않는다. 텍스트가 비었으면 아무것도 하지 않는다.
     * Gemini 호출이 실패하면 EMBEDDING_RATE_LIMITED·EMBEDDING_FAILED를 던지고 저장하지 않는다.
     * 호출하는 동안 DB 연결을 잡지 않도록 트랜잭션 밖에서 부르고, 저장만 짧은 트랜잭션으로 한다
     */
    void save(SaveEmbeddingCommand command);

    /** 임베딩을 지운다(숨김·삭제된 글). 없으면 아무것도 하지 않는다. AI 기능이 꺼져 있어도 지운다 */
    void delete(String target, Long targetId);

    /**
     * target 중 question과 가까운 대상을 유사도 높은 순으로 최대 limit개(1~50). 질문이 비었으면 빈 목록.
     * AI 기능이 꺼져 있으면 EMBEDDING_DISABLED. 숨김·삭제 여부는 확인하지 않으므로 부른 쪽이 다시 거른다
     */
    List<EmbeddingMatchResponse> search(String target, String question, int limit);
}
