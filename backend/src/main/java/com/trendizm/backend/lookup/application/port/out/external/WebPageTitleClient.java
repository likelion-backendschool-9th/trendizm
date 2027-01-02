package com.trendizm.backend.lookup.application.port.out.external;

import java.util.Optional;

/**
 * 게시판·글 페이지의 {@code <title>}과 본문을 읽는다. 구현체는 adapter/out/web/HttpWebPageTitleClient.
 * 사용자가 넣은 출처에서 만든 주소에 서버가 접속하므로, 구현체는 내부망 주소를 막고 시간·크기를 제한한다.
 * 실패하면 예외 대신 empty를 준다(게시판 이름은 없어도 문서는 정상이다).
 */
public interface WebPageTitleClient {

    /** 페이지를 받아 최종 주소·제목·본문을 준다. 못 받거나 제목이 없으면 empty */
    Optional<PageTitle> fetchTitle(String url);
}
