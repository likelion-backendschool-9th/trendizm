package com.trendizm.backend.lookup.application.port.out.external;

import java.util.Optional;

/**
 * 출처 주소가 리다이렉트로 옮겨 가는 주소(3xx 응답의 Location)를 읽는다. 구현체는 adapter/out/web/HttpWebRedirectClient.
 * 의견을 쓸 때, 규칙으로 나눌 수 없는 출처 주소를 그 주소로 다시 나눠 본다(MemeCreateServiceImpl).
 * 리다이렉트는 따라가지 않고 주소만 준다. 상대 서버가 정한 값이라 부르는 쪽이 규칙으로 검사한 뒤에만 쓴다.
 * 실패하면 예외 대신 empty다(받은 주소를 그대로 쓰면 된다).
 */
public interface WebRedirectClient {

    /** 한 번 요청해 3xx면 Location(절대 주소), 아니면 empty */
    Optional<String> redirectLocation(String url);
}
