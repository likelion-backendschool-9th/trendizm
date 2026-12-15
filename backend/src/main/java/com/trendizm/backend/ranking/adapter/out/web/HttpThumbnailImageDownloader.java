package com.trendizm.backend.ranking.adapter.out.web;

import com.trendizm.backend.global.web.ImageType;
import com.trendizm.backend.global.web.SafeHttpClient;
import com.trendizm.backend.global.web.SafeHttpClient.Fetched;
import com.trendizm.backend.global.web.SafeHttpClient.Response;
import com.trendizm.backend.ranking.application.port.out.external.DownloadedThumbnail;
import com.trendizm.backend.ranking.application.port.out.external.ThumbnailImageDownloader;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 썸네일 파이프라인이 찾은 이미지 주소에서 이미지를 받는다. 접속은 global.web.SafeHttpClient로 한다(내부망 차단 등).
 * Content-Type과 파일 앞부분이 모두 허용한 형식(global.web.ImageType: jpg·png·webp·gif)이어야 받는다.
 * SVG나 HTML을 이미지 주소로 받아 /images/** 로 내보내지 않게 하기 위해서다.
 * 받지 못하면(404·429 등) empty다.
 */
@Component
@RequiredArgsConstructor
public class HttpThumbnailImageDownloader implements ThumbnailImageDownloader {

    /** Instagram 썸네일(640px)은 100KB 안팎이다. 여유를 두고 5MB까지 받는다 */
    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    private final SafeHttpClient httpClient;

    @Override
    public Optional<DownloadedThumbnail> download(String imageUrl) {
        Response response = httpClient.fetch(imageUrl, ImageType.ACCEPT, MAX_IMAGE_BYTES);
        Fetched image = response.fetched();
        if (image == null) {
            return Optional.empty();
        }
        return ImageType.detect(image.contentType(), image.body())
                .map(type -> new DownloadedThumbnail(image.body(), type));
    }
}
