package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeListQuery;
import com.trendizm.backend.lookup.application.dto.MemeResponse;
import com.trendizm.backend.lookup.application.dto.MemeSummaryResponse;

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
    PageResponse<MemeSummaryResponse> getMemes(MemeListQuery query);

    /**
     * 단어가 같은 공개 문서 목록 (출처별, 공개 의견이 많은 순, 같으면 최근 등록순). 대소문자 무시, 띄어쓰기는 구분. 없으면 빈 목록.
     * sourceUrl을 주면 정규화한 주소가 같은 문서만 준다((단어, 출처) UNIQUE라 0개 또는 1개). 비어 있으면 출처로 거르지 않는다.
     * viewerId는 로그인한 사용자 id(내 문서인지, 신고했는지 표시용)이고 비로그인이면 null
     */
    PageResponse<MemeResponse> getMemesByWord(String word, String sourceUrl, Long viewerId, int page, int size);

    /** 문서 하나. 없거나 숨김이면 MEME_NOT_FOUND. viewerId는 로그인한 사용자 id이고 비로그인이면 null */
    MemeResponse getMeme(Long memeId, Long viewerId);
}
