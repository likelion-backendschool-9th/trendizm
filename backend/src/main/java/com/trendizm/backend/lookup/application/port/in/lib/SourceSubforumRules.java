package com.trendizm.backend.lookup.application.port.in.lib;

import com.trendizm.backend.global.web.MetaImageParser;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 게시판 페이지 제목에서 게시판 이름을 자르는 규칙. DB와 외부 접속을 쓰지 않는다.
 * 게시판 목록 주소는 출처 글로 만든다(SourcePost.boardUrl). 여기는 사이트마다 한 항목(페이지 호스트, 이름 자르는 법)이라,
 * 새 사이트는 항목과 테스트만 더하면 된다. 규칙이 없는 사이트, 로그인·오류 페이지 제목은 empty다.
 */
public final class SourceSubforumRules {

    private static final List<SiteRule> SITES = List.of(
            new SiteRule(siteHost("dcinside.com"), title -> stripSuffix(title, " - 커뮤니티 포털 디시인사이드")),
            new SiteRule(siteHost("theqoo.net"), title -> stripPrefix(title, "더쿠 - ")),
            new SiteRule(siteHost("instiz.net"), title -> stripSuffix(title, " | 인스티즈(instiz)")),
            new SiteRule(siteHost("ruliweb.com"), title -> stripSuffix(title, " | 루리웹")),
            new SiteRule(siteHost("fmkorea.com"), title -> stripSuffix(title, " - 에펨코리아")));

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
