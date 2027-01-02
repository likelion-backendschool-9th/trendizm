package com.trendizm.backend.lookup.adapter.out.web;

import com.trendizm.backend.global.web.SafeHttpClient;
import com.trendizm.backend.lookup.application.port.out.external.PageTitle;
import com.trendizm.backend.lookup.application.port.out.external.WebPageTitleClient;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 게시판·글 페이지의 {@code <title>}과 본문을 읽는다. 출처에서 만든 주소에 서버가 접속하므로
 * 접속은 global.web.SafeHttpClient로 한다(내부망 차단, 리다이렉트 검사, 시간 제한).
 * 크기는 썸네일 페이지 받기와 같은 MAX_PAGE_BYTES까지다. 실패하면 예외 대신 empty다.
 */
@Component
@RequiredArgsConstructor
public class HttpWebPageTitleClient implements WebPageTitleClient {

    /** 썸네일 페이지 받기(HttpWebImageClient.MAX_PAGE_BYTES)와 같은 상한 */
    static final int MAX_PAGE_BYTES = 1024 * 1024;

    private static final Pattern TITLE = Pattern.compile("<title[^>]*>(.*?)</title>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final SafeHttpClient httpClient;

    @Override
    public Optional<PageTitle> fetchTitle(String url) {
        return httpClient.getHtml(url, MAX_PAGE_BYTES).flatMap(page -> titleOf(page.html())
                .map(title -> new PageTitle(page.uri(), title, page.html())));
    }

    static Optional<String> titleOf(String html) {
        if (html == null) {
            return Optional.empty();
        }
        Matcher matcher = TITLE.matcher(html);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String title = matcher.group(1);
        return title == null ? Optional.empty() : Optional.of(title);
    }
}
