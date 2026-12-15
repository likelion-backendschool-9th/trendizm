package com.trendizm.backend.lookup.application.port;

import java.util.List;
import java.util.Optional;

/**
 * 다른 도메인이 밈 문서를 AI에 보낼 때 쓰는 문서 글(in 포트). 지금은 AI 판단 보조(aianalysis)가 부른다.
 * 글은 AI 검색 임베딩과 같다: 단어 + 제목 + 신뢰도 상위 공개 의견 3개(id 순)
 */
public interface MemeTextService {

    /** 문서 글. 없거나 숨기거나 지운 문서면 empty */
    Optional<String> getText(Long memeId);

    /** afterId보다 큰 공개·경고 문서 id를 id 순으로 최대 limit개(지운 문서 제외) */
    List<Long> getVisibleMemeIds(Long afterId, int limit);
}
