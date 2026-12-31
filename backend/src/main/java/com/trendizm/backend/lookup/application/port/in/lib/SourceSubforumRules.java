package com.trendizm.backend.lookup.application.port.in.lib;

import com.trendizm.backend.global.web.MetaImageParser;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 게시판 페이지 제목에서 게시판 이름을 자르는 규칙. DB와 외부 접속을 쓰지 않는다.
 * 게시판 목록 주소는 출처 글로 만든다(SourcePost.boardUrl). 여기는 사이트마다 한 항목(페이지 호스트, 이름 자르는 법)이라,
 * 새 사이트는 항목과 테스트만 더하면 된다. 규칙이 없는 사이트, 로그인·오류 페이지 제목은 empty다.
 */
public final class SourceSubforumRules {

    private static final Pattern INVEN_TITLE = Pattern.compile("(.+) - [^-]+ 인벤");
    private static final Pattern COOLENJOY_TITLE = Pattern.compile("(.+?)(?:\\s+(?:\\d+\\s+)?페이지)? \\| 쿨엔조이");

    private static final List<SiteRule> SITES = List.of(
            new SiteRule(siteHost("dcinside.com"), title -> stripSuffix(title, " - 커뮤니티 포털 디시인사이드")),
            new SiteRule(siteHost("theqoo.net"), title -> stripPrefix(title, "더쿠 - ")),
            new SiteRule(siteHost("instiz.net"), title -> stripSuffix(title, " | 인스티즈(instiz)")),
            new SiteRule(siteHost("ruliweb.com"), title -> stripSuffix(title, " | 루리웹")),
            new SiteRule(siteHost("fmkorea.com"), title -> stripSuffix(title, " - 에펨코리아")),
            new SiteRule(siteHost("clien.net"), title -> stripPrefix(title, "클리앙 : ")),
            new SiteRule(siteHost("mania.kr"), title -> stripSuffix(title, " - 매니아 커뮤니티")),
            new SiteRule(siteHost("extmovie.com"), title -> stripPrefix(title, "익스트림무비 - ")),
            new SiteRule(siteHost("dogdrip.net"), title -> stripSuffix(title, " - DogDrip.Net 개드립")),
            // 예: "리그오브레전드 인벤 LoL · e스포츠 이야기 게시판 - 리그오브레전드 인벤"
            new SiteRule(siteHost("inven.co.kr"), title -> firstGroup(title, INVEN_TITLE)),
            // 예: "지름/알뜰정보  페이지 | 쿨엔조이". 쪽 번호가 들어가기도 한다
            new SiteRule(siteHost("coolenjoy.net"), title -> firstGroup(title, COOLENJOY_TITLE)),
            new SiteRule(siteHost("bobaedream.co.kr"), title -> stripSuffix(title, " | 보배드림 커뮤니티")));
    // 오늘의유머("오늘의유머 -")·웃긴대학(게시판 이름만)·MLB파크(사이트 문구만)는 제목으로 그 사이트 형식인지 알 수 없어서
    // 규칙을 두지 않는다. 로그인·오류 페이지의 제목을 게시판 이름으로 저장할 수 있어서다. 네이트판·블라인드는 게시판이 없다

    private SourceSubforumRules() {
    }

    /**
     * 받은 페이지의 최종 주소(리다이렉트 뒤)와 {@code <title>}로 게시판 이름을 구한다.
     * 최종 주소의 호스트가 그 사이트가 아니거나, 제목이 그 사이트의 형식과 맞지 않으면 empty다
     * (로그인·오류 페이지의 제목을 저장하지 않기 위해서).
     */
    public static Optional<String> subforumName(URI finalUri, String title) {
        if (finalUri == null || title == null) {
            return Optional.empty();
        }
        String host = finalUri.getHost() == null ? "" : finalUri.getHost().toLowerCase(Locale.ROOT);
        String decoded = stripEdges(MetaImageParser.decode(title));
        if (decoded.isEmpty()) {
            return Optional.empty();
        }
        for (SiteRule site : SITES) {
            if (site.pageHost().test(host)) {
                return site.name().apply(decoded);
            }
        }
        return Optional.empty();
    }

    /** 이 주소의 사이트에 게시판 이름 규칙이 있는지. 없으면 게시판 페이지를 받아도 이름을 구할 수 없다 */
    public static boolean hasRule(String url) {
        String host;
        try {
            host = URI.create(url).getHost();
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (host == null) {
            return false;
        }
        String lower = host.toLowerCase(Locale.ROOT);
        return SITES.stream().anyMatch(site -> site.pageHost().test(lower));
    }

    /** 그 도메인이거나 하위 도메인 */
    private static Predicate<String> siteHost(String domain) {
        return host -> host.equals(domain) || host.endsWith("." + domain);
    }

    private static Optional<String> stripSuffix(String title, String suffix) {
        if (!title.endsWith(suffix)) {
            return Optional.empty();
        }
        return visibleName(title.substring(0, title.length() - suffix.length()));
    }

    private static Optional<String> stripPrefix(String title, String prefix) {
        if (!title.startsWith(prefix)) {
            return Optional.empty();
        }
        return visibleName(title.substring(prefix.length()));
    }

    private static Optional<String> firstGroup(String title, Pattern pattern) {
        Matcher matcher = pattern.matcher(title);
        return matcher.matches() ? visibleName(matcher.group(1)) : Optional.empty();
    }

    private static Optional<String> visibleName(String raw) {
        String name = stripEdges(raw);
        return name.isEmpty() ? Optional.empty() : Optional.of(name);
    }

    private static String stripEdges(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isEdgeSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && isEdgeSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isEdgeSpace(char ch) {
        return Character.isWhitespace(ch) || Character.isSpaceChar(ch);
    }

    /**
     * 사이트 하나의 규칙.
     *
     * @param pageHost 받은 페이지 최종 주소의 호스트가 이 사이트인지
     * @param name 디코딩·공백 제거를 마친 제목에서 게시판 이름을 자름
     */
    private record SiteRule(Predicate<String> pageHost, Function<String, Optional<String>> name) {
    }
}
