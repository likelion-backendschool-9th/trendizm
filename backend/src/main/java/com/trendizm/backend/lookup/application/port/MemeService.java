package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import com.trendizm.backend.lookup.application.dto.command.MemeListQuery;
import com.trendizm.backend.lookup.application.dto.LookupMemeResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse;
import java.util.Set;
import java.util.List;
import java.util.Collection;

/**
 * 밈 문서 조회. 숨김 문서는 어디에서도 보이지 않는다.
 * 같은 단어라도 출처가 다르면 다른 문서다. 단어로 찾으면 출처별 문서 목록을 주고, 화면에서 하나를 고른다.
 * 문서 생성은 첫 의견 작성 때 함께 한다(MemeInterpretationService.createInterpretation).
 */
public interface MemeService {

    /**
     * 공개 문서 목록. 공개 의견이 하나도 없는 문서(의견이 모두 숨겨진 문서)는 뺀다.
     * keyword가 비어 있지 않으면 단어에 keyword가 들어간 문서만(대소문자 무시), site는 출처 사이트로 거른다.
     */
    PageResponse<LookupMemesResponse> getMemes(MemeListQuery query);

    /**
     * 단어가 같은 공개 문서 목록 (출처별, 공개 의견이 많은 순, 같으면 최근 등록순). 대소문자 무시, 띄어쓰기는 구분. 없으면 빈 목록.
     * sourceUrl을 주면 같은 출처의 문서만 준다. 커뮤니티 글은 같은 글(SourcePost.parse, PC·모바일 주소 모두), 그 밖에는 정규화한 주소가 같은 문서다.
     * 문서를 만들 때 같은 단어·출처를 잠금으로 막아 보통 0개 또는 1개다. 비어 있으면 출처로 거르지 않는다.
     * viewerId는 로그인한 사용자 id(내 문서인지, 신고했는지 표시용)이고 비로그인이면 null
     */
    PageResponse<LookupMemesResponse.Search> getMemesByWord(String word, String sourceUrl, Long viewerId, int page, int size);

    /** 문서 하나. 없거나 숨김이면 MEME_NOT_FOUND. viewerId는 로그인한 사용자 id이고 비로그인이면 null */
    LookupMemeResponse getMeme(Long memeId, Long viewerId);

    /**
     * 검색창에서 검색했다고 알린다(MemeSearchedEvent, #194). 인기 검색어 집계와 로그인 회원의 활동 기록이 받는다.
     * 단어는 문서와 같은 정규화를 거쳐 낸다. clientIp는 비로그인 방문자를 구별하는 사용자 IP(X-Real-IP 원래 값, 검사는 받는 쪽이 한다)
     */
    void recordSearch(String word, Long viewerId, String clientIp);

    /** words 중 공개 문서가 있는 단어(경고 걸린 단어는 뺀다, 인기 검색어). words는 이미 정규화한 값이다 */
    Set<String> findWordsWithPublicMemes(Collection<String> words);

    /** ids 순서대로, 공개(경고 포함)이고 지우지 않은 문서만 */
    List<MemeCardResponse> getVisibleMemes(List<Long> ids);
}
