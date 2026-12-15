package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.lookup.application.dto.MemeSourceLinkResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import java.util.Collection;
import java.util.List;

/** 챗봇 답변의 근거로 쓸 밈 문서 조회 (in 포트). 임베딩 검색은 숨김 여부를 모르므로 여기서 다시 거른다 */
public interface MemeSourceService {

    /**
     * 문서들을 신뢰도 상위 의견과 함께, 넘긴 id 순서대로 준다. 숨겼거나 없는 문서는 빠진다.
     * 빠진 문서는 임베딩이 남아 있던 것이므로, 다음 검색에 걸리지 않게 지우도록 임베딩 스레드에 맡긴다(Gemini 호출 없음)
     */
    List<MemeSourceResponse> getSources(List<Long> memeIds);

    /** 지난 답변에 근거로 저장한 문서들의 단어와 출처. 의견은 읽지 않는다. 그사이 숨겼거나 없어진 문서는 빠지고, 순서는 정해지지 않는다 */
    List<MemeSourceLinkResponse> getLinks(Collection<Long> memeIds);
}
