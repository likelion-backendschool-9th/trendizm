package com.trendizm.backend.lookup.application.port.out.external;

import java.net.URI;

/**
 * 게시판 페이지에서 읽은 제목. finalUri는 리다이렉트를 따라간 뒤의 최종 주소다.
 * 모바일 게시판 주소는 데스크톱 목록으로 옮겨 가므로, 저장할 주소는 요청 주소가 아니라 이 값을 쓴다.
 */
public record PageTitle(URI finalUri, String title) {
}
