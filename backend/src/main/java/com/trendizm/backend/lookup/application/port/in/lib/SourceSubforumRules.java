package com.trendizm.backend.lookup.application.port.in.lib;

import com.trendizm.backend.global.web.MetaImageParser;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * 밈 출처 주소에서 게시판 목록 주소와 이름을 구하는 규칙. DB와 외부 접속을 쓰지 않는다.
 * 사이트마다 한 항목(호스트, 게시판 주소 만드는 법, 이름 자르는 법)이라, 새 사이트는 항목과 테스트만 더하면 된다.
 * 규칙이 없는 사이트, 허용하지 않는 글자가 있는 게시판 id, 로그인·오류 페이지 제목은 empty다.
 */
public final class SourceSubforumRules {

    /** 게시판 id·이름에 허용하는 글자. 다른 글자가 있으면 주소를 만들지 않는다(주소 조작 방지) */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_]+");

    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    private static final List<SiteRule> SITES = List.of(
            dcinside(),
            theqoo(),
            instiz(),
            ruliweb(),
            fmkorea());

    private SourceSubforumRules() {
    }

    /**
     * 정규화된 글 주소(SourceUrl.normalize 결과)로 접속할 게시판 주소를 만든다. 규칙이 없으면 empty.
     */
    public static Optional<String> subforumUrl(String sourceUrl) {
        URI uri = parse(sourceUrl);
        if (uri == null) {
            return Optional.empty();
        }
        String host = hostOf(uri);
        for (SiteRule site : SITES) {
            if (site.sourceHost(host)) {
                return site.boardUrlFrom(uri);
            }
        }
        return Optional.empty();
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
        String host = hostOf(finalUri);
        String decoded = stripEdges(MetaImageParser.decode(title));
        if (decoded.isEmpty()) {
            return Optional.empty();
        }
        for (SiteRule site : SITES) {
            if (site.pageHost(host)) {
                return site.name(decoded);
            }
        }
        return Optional.empty();
    }

    private static SiteRule dcinside() {
        return new SiteRule(
                // 글 주소는 정규화로 모바일 주소(m.dcinside.com/board|mini/ID/N)가 된다(SourceUrl, #341). gall은 정규화에 안 맞는 예전 값용
                host -> host.equals("gall.dcinside.com") || host.equals("m.dcinside.com"),
                SourceSubforumRules::dcinsideBoardUrl,
                host -> host.equals("dcinside.com") || host.endsWith(".dcinside.com"),
                title -> stripSuffix(title, " - 커뮤니티 포털 디시인사이드"));
    }

    private static Optional<String> dcinsideBoardUrl(URI uri) {
        String host = hostOf(uri);
        String path = pathOf(uri);
        if (host.equals("gall.dcinside.com")) {
            String id = queryParam(uri, "id");
            if (!token(id)) {
                return Optional.empty();
            }
            return switch (path) {
                case "/board/view" -> Optional.of("https://gall.dcinside.com/board/lists/?id=" + id);
                case "/mgallery/board/view" -> Optional.of("https://gall.dcinside.com/mgallery/board/lists/?id=" + id);
                case "/mini/board/view" -> Optional.of("https://gall.dcinside.com/mini/board/lists/?id=" + id);
                default -> Optional.empty();
            };
        }
        if (host.equals("m.dcinside.com")) {
            // 모바일 게시판 주소도 데스크톱 브라우저(우리 서버 포함)로 열면 데스크톱 목록으로 옮겨진다
            String[] parts = segments(path);
            if (parts.length == 3 && (parts[0].equals("board") || parts[0].equals("mini"))
                    && token(parts[1]) && digits(parts[2])) {
                return Optional.of("https://m.dcinside.com/" + parts[0] + "/" + parts[1]);
            }
        }
        return Optional.empty();
    }

    private static SiteRule theqoo() {
        return new SiteRule(
                host -> host.equals("theqoo.net"),
                uri -> twoSegmentBoard(uri, "https://theqoo.net/"),
                host -> host.equals("theqoo.net") || host.endsWith(".theqoo.net"),
                title -> stripPrefix(title, "더쿠 - "));
    }

    private static SiteRule instiz() {
        return new SiteRule(
                host -> host.equals("instiz.net"),
                uri -> twoSegmentBoard(uri, "https://www.instiz.net/"),
                host -> host.equals("instiz.net") || host.endsWith(".instiz.net"),
                title -> stripSuffix(title, " | 인스티즈(instiz)"));
    }

    private static SiteRule ruliweb() {
        return new SiteRule(
                // 모바일 글 주소(m.ruliweb.com)는 정규화로 m.이 빠져 ruliweb.com이 된다. 경로 모양은 같고 게시판 주소는 bbs로 만든다
                host -> host.equals("bbs.ruliweb.com") || host.equals("ruliweb.com"),
                SourceSubforumRules::ruliwebBoardUrl,
                host -> host.equals("ruliweb.com") || host.endsWith(".ruliweb.com"),
                title -> stripSuffix(title, " | 루리웹"));
    }

    private static Optional<String> ruliwebBoardUrl(URI uri) {
        String[] parts = segments(pathOf(uri));
        if (parts.length == 5 && parts[1].equals("board") && parts[3].equals("read")
                && token(parts[0]) && token(parts[2]) && digits(parts[4])) {
            return Optional.of("https://bbs.ruliweb.com/" + parts[0] + "/board/" + parts[2]);
        }
        return Optional.empty();
    }

    private static SiteRule fmkorea() {
        return new SiteRule(
                host -> host.equals("fmkorea.com"),
                SourceSubforumRules::fmkoreaBoardUrl,
                host -> host.equals("fmkorea.com") || host.endsWith(".fmkorea.com"),
                title -> stripSuffix(title, " - 에펨코리아"));
    }

    /** 게시판/글번호 두 조각일 때만 받는다. 짧은 주소(글 번호만)는 게시판을 알 수 없어 empty, 게시판 조각이 숫자만이어도 empty */
    private static Optional<String> fmkoreaBoardUrl(URI uri) {
        String[] parts = segments(pathOf(uri));
        if (parts.length == 2 && token(parts[0]) && !digits(parts[0]) && digits(parts[1])) {
            return Optional.of("https://www.fmkorea.com/" + parts[0]);
        }
        return Optional.empty();
    }

    private static Optional<String> twoSegmentBoard(URI uri, String prefix) {
        String[] parts = segments(pathOf(uri));
        if (parts.length == 2 && token(parts[0]) && digits(parts[1])) {
            return Optional.of(prefix + parts[0]);
        }
        return Optional.empty();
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

    private static URI parse(String sourceUrl) {
        if (sourceUrl == null || sourceUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(sourceUrl);
            return uri.getHost() == null ? null : uri;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String hostOf(URI uri) {
        String host = uri.getHost();
        return host == null ? "" : host.toLowerCase(Locale.ROOT);
    }

    private static String pathOf(URI uri) {
        String path = uri.getPath();
        if (path == null || path.isEmpty()) {
            return "";
        }
        return path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
    }

    private static String[] segments(String path) {
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        if (trimmed.isEmpty()) {
            return new String[0];
        }
        return trimmed.split("/", -1);
    }

    /** 쿼리에서 이름으로 값을 찾는다. 파라미터 순서와 관계없다. 같은 이름이 여러 개면 처음 것 */
    private static String queryParam(URI uri, String name) {
        String query = uri.getRawQuery();
        if (query == null || query.isEmpty()) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }

    private static boolean token(String value) {
        return value != null && TOKEN.matcher(value).matches();
    }

    private static boolean digits(String value) {
        return value != null && DIGITS.matcher(value).matches();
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
     * @param sourceHost 정규화된 글 주소의 호스트가 이 사이트인지
     * @param boardUrl 글 주소로 게시판 목록 주소를 만듦. 해당 없으면 empty
     * @param pageHost 받은 페이지 최종 주소의 호스트가 이 사이트인지
     * @param name 디코딩·공백 제거를 마친 제목에서 게시판 이름을 자름
     */
    private record SiteRule(
            Function<String, Boolean> sourceHostMatch,
            Function<URI, Optional<String>> boardUrlFromSource,
            Function<String, Boolean> pageHostMatch,
            Function<String, Optional<String>> nameFromTitle
    ) {
        boolean sourceHost(String host) {
            return Boolean.TRUE.equals(sourceHostMatch.apply(host));
        }

        Optional<String> boardUrlFrom(URI uri) {
            return boardUrlFromSource.apply(uri);
        }

        boolean pageHost(String host) {
            return Boolean.TRUE.equals(pageHostMatch.apply(host));
        }

        Optional<String> name(String title) {
            return nameFromTitle.apply(title);
        }
    }
}
