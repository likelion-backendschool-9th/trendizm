package com.trendizm.backend.lookup.domain.enums;

/**
 * 밈 문서 공개 상태. memes.status에 이름 그대로 저장한다.
 * 운영 DB에는 Hibernate가 만든 memes_status_check가 있어서 값을 추가하면 배포 전에 운영 DB를 직접 고쳐야 한다.
 */
public enum MemeStatus {
    /** 공개 */
    PUBLIC,
    /**
     * 경고. 관리자가 비윤리적인(혐오·비하) 단어로 지정했다. 경고는 단어 단위라 같은 단어의 문서가 모두 이 상태가 된다.
     * 공개 문서와 똑같이 검색·목록·단건 조회에 나오고, 응답의 warned로 화면이 안내만 띄운다(서버는 막지 않는다)
     */
    WARNED,
    /** 숨김. 검색·목록·단건 조회 모두에서 보이지 않는다 */
    HIDDEN
}
