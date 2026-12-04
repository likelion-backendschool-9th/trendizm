package com.trendizm.backend.ranking.application.port.out.external;

import java.util.Optional;

/**
 * LinkThumbnailPipeline이 찾은 썸네일 이미지 주소에서 이미지를 받는다. 구현체는 adapter/out/web/HttpThumbnailImageDownloader.
 * 허용한 형식(global.web.ImageType)이 아니거나, 너무 크거나, 받지 못하면 empty.
 */
public interface ThumbnailImageDownloader {

    Optional<DownloadedThumbnail> download(String imageUrl);
}
