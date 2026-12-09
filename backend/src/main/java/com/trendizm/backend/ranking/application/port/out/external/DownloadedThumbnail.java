package com.trendizm.backend.ranking.application.port.out.external;

import com.trendizm.backend.global.web.ImageType;

/** ThumbnailImageDownloader가 받은 이미지. type은 Content-Type과 파일 앞부분으로 확인한 형식이다 */
public record DownloadedThumbnail(byte[] content, ImageType type) {
}
