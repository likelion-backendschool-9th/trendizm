package com.trendizm.backend.global.web;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 외부에서 받아 우리 주소(/images/**)로 내보내는 이미지 형식. 이 밖의 형식(SVG 등)은 받지 않는다.
 * SVG는 스크립트를 담을 수 있어서, 우리 주소로 내려주면 XSS가 될 수 있다.
 * Content-Type과 파일 앞부분(매직 넘버)이 모두 맞아야 이미지로 본다(detect).
 * 쓰는 곳: 순위 링크 썸네일(ranking HttpThumbnailImageDownloader). lookup의 ThumbnailImageType과 같은 규칙이다.
 */
public enum ImageType {

    JPG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp"),
    GIF("gif", "image/gif");

    /** 이미지를 받을 때 보내는 Accept 헤더 */
    public static final String ACCEPT = "image/jpeg,image/png,image/webp,image/gif";

    private final String extension;
    private final String contentType;

    ImageType(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }

    /** Content-Type 헤더(예: "image/jpeg; charset=...")와 파일 앞부분이 모두 이 형식이면 그 형식. 아니면 empty */
    public static Optional<ImageType> detect(String contentTypeHeader, byte[] content) {
        if (contentTypeHeader == null || content == null) {
            return Optional.empty();
        }
        String mediaType = contentTypeHeader.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(type -> type.contentType.equals(mediaType))
                .filter(type -> type.matches(content))
                .findFirst();
    }

    /** 확장자로 찾는다. 예: "jpg" → JPG */
    public static Optional<ImageType> fromExtension(String extension) {
        return Arrays.stream(values()).filter(type -> type.extension.equals(extension)).findFirst();
    }

    /** 파일 앞부분(매직 넘버)이 이 형식과 맞는지. Content-Type만 믿고 HTML 같은 다른 파일을 이미지로 저장하지 않게 한다 */
    boolean matches(byte[] content) {
        return switch (this) {
            case JPG -> startsWith(content, 0, 0xFF, 0xD8, 0xFF);
            case PNG -> startsWith(content, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
            case GIF -> startsWith(content, 0, 'G', 'I', 'F', '8');
            case WEBP -> startsWith(content, 0, 'R', 'I', 'F', 'F') && startsWith(content, 8, 'W', 'E', 'B', 'P');
        };
    }

    private static boolean startsWith(byte[] content, int offset, int... expected) {
        if (content.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((content[offset + i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }
}
