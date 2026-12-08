package com.trendizm.backend.feed.application.port.in.lib;

import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 순위 링크 주소에서 피드로 모을 영상의 플랫폼과 영상 ID를 꺼낸다. 피드 수집이 대상을 고를 때 쓴다.
 * 꺼낸 (플랫폼, 영상 ID)로 같은 영상을 하나로 묶고, 이미 피드에 있는 영상을 뺀다.
 * 받는 주소(http·https, 호스트 앞의 www.·m.·mobile.은 무시한다)
 * - YouTube: youtube.com/watch?v={id}, youtube.com/shorts/{id}, youtube.com/embed/{id}, youtube.com/live/{id}, youtu.be/{id}
 * - Instagram: instagram.com/p/{id}/, /reel/{id}/, /reels/{id}/, /tv/{id}/ (앞에 작성자 계정이 붙은 주소 포함). 사진 게시물인지는
 *   주소로 알 수 없어서 파이프라인이 거른다
 * - X: x.com·twitter.com/{계정 또는 i}/status/{번호}
 * - TikTok: tiktok.com/@{계정}/video/{번호}. 사진 게시물(/photo/)과 짧은 주소(vt.tiktok.com)는 받지 않는다
 * 그 밖의 주소(Threads, 프로필, 검색 결과 등)는 empty다.
 */
public final class FeedSourceUrl {

    /** 꺼낸 영상. externalId는 영문·숫자·_·-만 들어 있다(썸네일 파일명에 그대로 쓴다) */
    public record FeedSource(FeedPlatform platform, String externalId) {
    }

    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern YOUTUBE_PATH = Pattern.compile("^/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{11})/?$");
    private static final Pattern YOUTU_BE_PATH = Pattern.compile("^/([A-Za-z0-9_-]{11})/?$");
    private static final Pattern INSTAGRAM_PATH =
            Pattern.compile("^/(?:[A-Za-z0-9._]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]{1,64})/?$");
    private static final Pattern X_PATH = Pattern.compile("^/(?:[A-Za-z0-9_]{1,30}|i(?:/web)?)/status(?:es)?/(\\d{1,30})(?:/.*)?$");
    private static final Pattern TIKTOK_PATH = Pattern.compile("^/@[A-Za-z0-9._-]{1,64}/video/(\\d{1,30})/?$");

    private FeedSourceUrl() {
    }

    public static Optional<FeedSource> parse(String url) {
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = new URI(url.strip());
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !scheme.equals("http")) {
            return Optional.empty();
        }
        String host = host(uri);
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        return switch (host) {
            case "youtube.com", "music.youtube.com" -> youtube(path, uri.getRawQuery());
            case "youtu.be" -> match(YOUTU_BE_PATH, path, FeedPlatform.youtube);
            case "instagram.com" -> match(INSTAGRAM_PATH, path, FeedPlatform.instagram);
            case "x.com", "twitter.com" -> match(X_PATH, path, FeedPlatform.x);
            case "tiktok.com" -> match(TIKTOK_PATH, path, FeedPlatform.tiktok);
            default -> Optional.empty();
        };
    }

    /** 소문자 호스트. 앞의 www.·m.·mobile.은 뗀다. 없으면 빈 문자열 */
    private static String host(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        for (String prefix : new String[] {"www.", "m.", "mobile."}) {
            if (host.startsWith(prefix)) {
                return host.substring(prefix.length());
            }
        }
        return host;
    }

    private static Optional<FeedSource> youtube(String path, String query) {
        if (path.equals("/watch") || path.equals("/watch/")) {
            if (query == null) {
                return Optional.empty();
            }
            for (String pair : query.split("&")) {
                if (pair.startsWith("v=") && YOUTUBE_ID.matcher(pair.substring(2)).matches()) {
                    return Optional.of(new FeedSource(FeedPlatform.youtube, pair.substring(2)));
                }
            }
            return Optional.empty();
        }
        return match(YOUTUBE_PATH, path, FeedPlatform.youtube);
    }

    private static Optional<FeedSource> match(Pattern pattern, String path, FeedPlatform platform) {
        Matcher matcher = pattern.matcher(path);
        return matcher.matches() ? Optional.of(new FeedSource(platform, matcher.group(1))) : Optional.empty();
    }
}
