package com.trendizm.backend.lookup.application.port.out.external;

import java.util.Optional;

/**
 * 출처 글 주소가 리다이렉트로 옮겨 가는 주소(3xx 응답의 Location)를 읽는다. 구현체는 adapter/out/web/HttpWebRedirectClient.
 * 예: 디시 모바일 글 주소는 데스크톱 글 주소로 301을 준다. 그 주소로 게시판 규칙(SourceSubforumRules)을 다시 적용한다.
 * 리다이렉트는 따라가지 않고 주소만 준다. 상대 서버가 정한 값이라 부르는 쪽이 규칙으로 검사한 뒤에만 쓴다.
 * 실패하면 예외 대신 empty다(게시판 이름은 없어도 문서는 정상이다).
 */
public interface WebRedirectClient {

    /** 한 번 요청해 3xx면 Location(절대 주소), 아니면 empty */
    Optional<String> redirectLocation(String url);
}
