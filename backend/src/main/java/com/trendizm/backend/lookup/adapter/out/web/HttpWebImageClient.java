package com.trendizm.backend.lookup.adapter.out.web;

import com.trendizm.backend.global.web.MetaImageParser;
import com.trendizm.backend.global.web.SafeHttpClient;
import com.trendizm.backend.lookup.application.port.out.external.DownloadedImage;
import com.trendizm.backend.lookup.application.port.out.external.WebImageClient;
import com.trendizm.backend.lookup.domain.enums.ThumbnailImageType;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 출처 페이지의 메타데이터에서 대표 이미지를 찾고 받아 온다. 사용자가 넣은 주소에 서버가 접속하므로
 * 접속은 global.web.SafeHttpClient로 한다(내부망 차단, 리다이렉트 검사, 시간 제한).
 * 크기는 페이지 MAX_PAGE_BYTES, 이미지 MAX_IMAGE_BYTES까지 받는다.
 * 이미지는 Content-Type과 파일 앞부분이 모두 허용한 형식(ThumbnailImageType)이어야 받는다.
 */
@Component
@RequiredArgsConstructor
public class HttpWebImageClient implements WebImageClient {

    static final int MAX_PAGE_BYTES = 1024 * 1024;
    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    private final SafeHttpClient httpClient;

    @Override
    public Optional<String> findImageUrl(String pageUrl) {
        return httpClient.getHtml(pageUrl, MAX_PAGE_BYTES)
                .flatMap(page -> MetaImageParser.find(page.html(), page.uri()));
    }

    @Override
    public Optional<DownloadedImage> download(String imageUrl) {
        return httpClient.get(imageUrl, "image/jpeg,image/png,image/webp,image/gif", MAX_IMAGE_BYTES)
                .flatMap(image -> ThumbnailImageType.fromContentType(image.contentType())
                        .filter(type -> type.matches(image.body()))
                        .map(type -> new DownloadedImage(image.body(), type)));
    }
}
