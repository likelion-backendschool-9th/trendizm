package com.trendizm.backend.ranking.application.port.in.lib;

import com.trendizm.backend.ranking.domain.enums.Platform;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * 순위 링크 썸네일 파일명: {수집 시각 YYYYMMDD-HHmmss}-{플랫폼}-{카테고리 slug}-{키워드}-{표시 순서 두 자리}.{확장자}
 * 예: 20261204-020000-instagram-food-두쫀쿠-01.jpg, 20261204-014900-youtube-film-animation-Girl_Grip-10.webp
 * - 수집 시각은 스냅샷의 collectedAt(초까지)이다. 같은 스냅샷을 다시 받아도 같은 이름이 된다.
 * - 같은 키워드가 여러 카테고리·플랫폼에 동시에 있을 수 있어서 플랫폼과 카테고리를 넣는다.
 * - 순위 번호는 넣지 않는다. 관리자 편집판에서 순위를 옮기면 바뀌기 때문이다.
 * - 표시 순서는 순위 안 링크 순서(sortOrder)에 1을 더한 값이고, 두 자리로 쓴다(화면의 첫 번째 링크가 01).
 * - 확장자는 저장한 그림의 형식이다(ImageType: jpg·png·webp·gif).
 * - slug는 영문 소문자·숫자·하이픈이라(카테고리 편집의 검사) 그대로 쓴다. 그 밖의 글자가 들어 있으면 키워드처럼 바꾼다.
 * - 키워드에서 글자(한글 포함)·숫자가 아닌 것(공백, /, ., - 등)은 _로 바꾸고, 이어진 _는 하나로 줄인다.
 *   유니코드는 NFC로 맞춘다(같은 한글이 다른 바이트로 들어와 다른 파일이 되지 않게).
 * - 파일명은 리눅스 파일명 한도(255바이트)보다 짧게 MAX_BYTES 안으로 줄인다. 넘으면 키워드 끝을 자른다.
 * 표시 순서 뒤에 꼬리표를 붙인 이름도 있다(forLink: -L{링크 id}, uploaded: -L{링크 id}-{올린 시각 14자리}).
 * 키워드에는 -가 없고 표시 순서는 10자리를 넘지 않아서(올린 시각 14자리와 다르다), 이름을 뒤에서부터 나누면
 * 확장자·꼬리표·표시 순서·키워드가 한 가지로만 나뉘고 남은 앞부분(시각·플랫폼 뒤)이 slug다.
 * 그래서 종류(of·forLink·uploaded)나 slug·키워드가 다른 이름끼리는 겹치지 않는다. slug의 -를 그대로 두어도 된다.
 */
public final class RankingThumbnailFilename {

    /** 파일명 최대 바이트(UTF-8). 리눅스 파일명 한도 255바이트보다 작게 둔다 */
    static final int MAX_BYTES = 200;

    /** 키워드 부분 최대 글자 수 */
    static final int KEYWORD_MAX_LENGTH = 40;

    /** 카테고리 부분 최대 글자 수 */
    static final int CATEGORY_MAX_LENGTH = 30;

    /** 스냅샷 수집 시각 */
    private static final DateTimeFormatter COLLECTED_AT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** 카테고리 편집에서 받는 slug(SaveRankingCategoriesRequest). 이 모양이면 그대로 쓴다 */
    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    /** 직접 올린 썸네일의 올린 시각 */
    private static final DateTimeFormatter UPLOADED_AT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private RankingThumbnailFilename() {
    }

    public static String of(LocalDateTime collectedAt, Platform platform, String categorySlug, String keyword,
                            int sortOrder, String extension) {
        return build(collectedAt, platform, categorySlug, keyword, sortOrder, null, extension);
    }

    /**
     * of에 링크 id를 붙인 이름. 예: 20261204-020000-instagram-food-두쫀쿠-01-L123.jpg
     * 편집판에서 순위·링크 순서·키워드를 고치면 of의 이름을 다른 링크가 이미 쓰고 있을 수 있다. 썸네일 받아오기가 그때 대신 쓴다.
     * 링크 id가 들어가서 다른 링크와 겹치지 않고, 같은 링크는 다시 받아도 같은 이름이다
     */
    public static String forLink(LocalDateTime collectedAt, Platform platform, String categorySlug, String keyword,
                                 int sortOrder, Long linkId, String extension) {
        return build(collectedAt, platform, categorySlug, keyword, sortOrder, "L" + linkId, extension);
    }

    /**
     * 관리자가 직접 올린 썸네일. 링크 id와 올린 시각을 붙인다. 예: 20261204-020000-instagram-food-두쫀쿠-01-L123-20261203153012.jpg
     * 올릴 때마다 이름(주소)이 바뀐다. 같은 주소에 다른 그림을 덮어쓰면 브라우저가 캐시에 남은 예전 그림을 보여 줄 수 있어서다
     */
    public static String uploaded(LocalDateTime collectedAt, Platform platform, String categorySlug, String keyword,
                                  int sortOrder, Long linkId, LocalDateTime uploadedAt, String extension) {
        return build(collectedAt, platform, categorySlug, keyword, sortOrder,
                "L" + linkId + "-" + uploadedAt.format(UPLOADED_AT), extension);
    }

    /** tag가 있으면 표시 순서 뒤에 -tag를 붙인다. tag는 영문·숫자·-만 쓴다 */
    private static String build(LocalDateTime collectedAt, Platform platform, String categorySlug, String keyword,
                                int sortOrder, String tag, String extension) {
        String prefix = collectedAt.format(COLLECTED_AT) + "-" + platform.name() + "-" + slug(categorySlug) + "-";
        String suffix = "-" + String.format("%02d", sortOrder + 1) + (tag == null ? "" : "-" + tag) + "." + extension;
        String cleanedKeyword = clean(keyword, KEYWORD_MAX_LENGTH, "keyword");
        while (bytes(prefix + cleanedKeyword + suffix) > MAX_BYTES && cleanedKeyword.length() > 1) {
            cleanedKeyword = cleanedKeyword.substring(0, cleanedKeyword.offsetByCodePoints(cleanedKeyword.length(), -1));
        }
        return prefix + cleanedKeyword + suffix;
    }

    /**
     * thumbnail 칼럼 값이 이 서버에 저장한 파일명이면 true. 예전에 넣은 이미지 주소(https://...)와 null은 false.
     * 파일명에는 / 가 들어가지 않고 주소에는 항상 들어간다
     */
    public static boolean isStoredFilename(String thumbnail) {
        return thumbnail != null && !thumbnail.isBlank() && !thumbnail.contains("/");
    }

    /** 확장자. 예: "20261204-020000-instagram-food-두쫀쿠-01.jpg" → "jpg" */
    public static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1);
    }

    /** 카테고리 slug. 영문 소문자·숫자·하이픈이면(CATEGORY_MAX_LENGTH 글자까지) 그대로, 아니면 키워드처럼 글자·숫자만 남긴다 */
    static String slug(String categorySlug) {
        if (categorySlug != null && categorySlug.length() <= CATEGORY_MAX_LENGTH && SLUG.matcher(categorySlug).matches()) {
            return categorySlug;
        }
        return clean(categorySlug, CATEGORY_MAX_LENGTH, "category");
    }

    /** 글자·숫자만 남기고 나머지는 _로 바꾼다. 앞뒤 _는 지우고, 비면 fallback, maxLength 글자까지 자른다 */
    static String clean(String value, int maxLength, String fallback) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFC);
        StringBuilder cleaned = new StringBuilder();
        normalized.codePoints().forEach(codePoint -> {
            if (Character.isLetterOrDigit(codePoint)) {
                cleaned.appendCodePoint(codePoint);
            } else if (cleaned.isEmpty() || cleaned.charAt(cleaned.length() - 1) != '_') {
                cleaned.append('_');
            }
        });
        String trimmed = cleaned.toString().replaceAll("^_+|_+$", "");
        if (trimmed.isEmpty()) {
            return fallback;
        }
        if (trimmed.codePointCount(0, trimmed.length()) > maxLength) {
            trimmed = trimmed.substring(0, trimmed.offsetByCodePoints(0, maxLength)).replaceAll("_+$", "");
        }
        return trimmed;
    }

    private static int bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }
}
