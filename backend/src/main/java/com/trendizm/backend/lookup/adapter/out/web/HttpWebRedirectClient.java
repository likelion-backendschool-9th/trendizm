package com.trendizm.backend.lookup.adapter.out.web;

import com.trendizm.backend.global.web.SafeHttpClient;
import com.trendizm.backend.lookup.application.port.out.external.WebRedirectClient;
import java.net.URI;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 출처 글 주소의 리다이렉트 주소(Location)를 읽는다. 사용자가 넣은 출처에 서버가 접속하므로
 * global.web.SafeHttpClient로 한다(내부망 차단, 시간 제한). 리다이렉트는 따라가지 않고 본문도 읽지 않는다.
 */
@Component
@RequiredArgsConstructor
public class HttpWebRedirectClient implements WebRedirectClient {

    private final SafeHttpClient httpClient;

    @Override
    public Optional<String> redirectLocation(String url) {
        return httpClient.redirectLocation(url).map(URI::toString);
    }
}
