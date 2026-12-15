package com.trendizm.backend.feed.application.port.in.lib;

import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 피드 썸네일 파일명: {YYYYMMDD}-{HHmmSS}-feeds-{플랫폼}-{영상 ID}.{확장자}. 예: 20261206-153000-feeds-instagram-DgglpMLzLCk.jpg
 * 날짜와 시각은 결과 폴더 이름(feeds_YYYYMMDD_HHmmSS, 한국 시각)에서 가져온다. 같은 수집에서 받은 파일은 앞부분이 같다.
 * 업로드 이미지 폴더의 feeds(피드 썸네일만 두는 폴더)에 저장하고, feeds.thumbnail에는 이 파일명을 넣는다.
 * 주소(/images/feeds/{파일명})는 FeedResponse가 만든다. 주소에 그대로 넣을 수 있는 글자(숫자·영문·-·_·.)만 쓴다.
 */
public final class FeedThumbnailFilename {

    private static final Pattern FOLDER = Pattern.compile("^feeds_(\\d{8})_(\\d{6})$");
    private static final Pattern EXTERNAL_ID = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final Pattern EXTENSION = Pattern.compile("^[a-z]{3,4}$");

    private FeedThumbnailFilename() {
    }

    /** 결과 폴더 이름이 형식(feeds_YYYYMMDD_HHmmSS)과 다르거나 영상 ID·확장자에 쓸 수 없는 글자가 있으면 IllegalArgumentException */
    public static String of(String folder, FeedPlatform platform, String externalId, String extension) {
        Matcher matcher = FOLDER.matcher(folder == null ? "" : folder);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("결과 폴더 이름이 형식과 다릅니다: " + folder);
        }
        if (externalId == null || !EXTERNAL_ID.matcher(externalId).matches()) {
            throw new IllegalArgumentException("파일명에 쓸 수 없는 영상 ID: " + externalId);
        }
        if (extension == null || !EXTENSION.matcher(extension).matches()) {
            throw new IllegalArgumentException("파일명에 쓸 수 없는 확장자: " + extension);
        }
        return matcher.group(1) + "-" + matcher.group(2) + "-feeds-" + platform.name() + "-" + externalId + "." + extension;
    }
}
