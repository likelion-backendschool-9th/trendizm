package com.trendizm.backend.item.application.port.out.external;

/** 질문 글을 누가 봤는지 잠시 기록한다 (out 포트). 같은 회원이 다시 볼 때 조회수를 또 올리지 않는 데 쓴다 */
public interface ItemViewStore {

    /** 이 회원이 이 질문 글을 처음 봤으면(기록이 없거나 만료됐으면) 기록하고 true, 이미 봤으면 false */
    boolean markViewed(Long questionId, Long userId);
}
