package com.trendizm.backend.lookup.application.port;

/**
 * 밈 문서 출처 게시판. 문서가 새로 만들어지면 커밋 뒤에 따로(비동기) 게시판 페이지에 접속해 이름과 주소를 채운다.
 * 규칙이 없는 사이트이거나 못 구하면 두 값은 null로 두고, 화면은 게시판 줄을 숨긴다.
 */
public interface MemeSourceSubforumService {

    /** 문서의 출처 게시판을 채운다. 이미 있거나, 문서가 없거나 지워졌거나, 이름을 못 구하면 아무것도 하지 않는다 */
    void fillSourceSubforum(Long memeId);
}
