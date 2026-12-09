package com.trendizm.backend.lookup.domain.enums;

/**
 * 밈 의견 공개 상태. meme_interpretations.status에 이름 그대로 저장한다.
 * 밈 문서의 MemeStatus와 따로 둔다(문서에는 경고 상태가 더 생길 예정이고, 의견에는 필요 없다).
 * 운영 DB에는 meme_interpretations_status_check(PUBLIC, HIDDEN)가 있어서 값을 추가하면 운영 DB도 직접 고쳐야 한다.
 */
public enum MemeInterpretationStatus {
    /** 공개 */
    PUBLIC,
    /** 관리자가 숨김. 목록·단건 조회·투표·댓글 모두에서 없는 의견으로 본다 */
    HIDDEN
}
