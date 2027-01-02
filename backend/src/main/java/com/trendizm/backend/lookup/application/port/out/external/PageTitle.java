package com.trendizm.backend.lookup.application.port.out.external;

import java.net.URI;

/**
 * 받은 페이지의 최종 주소·제목·본문. finalUri는 리다이렉트를 따라간 뒤의 최종 주소다.
 * 모바일 게시판 주소는 데스크톱 목록으로 옮겨 가므로, 저장할 주소는 요청 주소가 아니라 이 값을 쓴다.
 * html은 제목에 게시판이 없는 글 페이지(네이트판)에서 게시판 링크를 읽을 때 쓴다. 크기 상한은 구현체가 지킨다
 */
public record PageTitle(URI finalUri, String title, String html) {
}
