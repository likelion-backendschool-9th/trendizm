package com.trendizm.backend.lookup.domain.vo;

import com.trendizm.backend.lookup.domain.enums.SourceSite;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 커뮤니티 글 하나를 가리키는 (사이트, 게시판 id, 글 id). memes.source_site·source_subforum·source_post_id에 저장한다.
 * 같은 글의 데스크톱·모바일·짧은 주소가 모두 같은 값이 되므로, 주소 모양과 관계없이 같은 문서로 본다.
 * 주소는 저장하지 않고 이 값으로 만든다(desktopUrl, mobileUrl, boardUrl).
 *
 * <p>사이트마다 규칙 한 묶음(parse의 호스트 분기, 주소 만드는 분기)이다. 규칙이 없는 사이트나 모양이 다른 주소는 parse가 empty이고,
 * 그런 출처는 지금처럼 정규화한 주소(SourceUrl)를 source_url에 저장한다.
 * 게시판·글 id에는 정해진 글자만 받는다(TOKEN, DIGITS). 다른 글자가 있으면 나누지 않는다(주소 조작 방지).
 *
 * @param subforum 게시판 id. 짧은 주소처럼 게시판을 모르면 null. postIdPerSubforum인 사이트는 늘 있다
 */
public record SourcePost(SourceSite site, String subforum, String postId) {

    /** 게시판 id·주소 조각에 허용하는 글자. 길이는 칼럼(Meme.MAX_SOURCE_ID_LENGTH, 100자)에 맞춘다 */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_]{1,100}");
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1,100}");

    public SourcePost {
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(postId, "postId");
        if (site.isPostIdPerSubforum()) {
            Objects.requireNonNull(subforum, "subforum");
        }
    }

    /** 주소를 나눈다. 규칙이 있는 사이트의 글 주소가 아니면 empty. 앞뒤 공백, 대소문자가 다른 호스트, 끝의 /, 쿼리 순서는 상관없다 */
    public static Optional<SourcePost> parse(String url) {
        URI uri = toUri(url);
        if (uri == null) {
            return Optional.empty();
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String[] parts = segments(uri);
        return Optional.ofNullable(switch (host) {
            case "gall.dcinside.com" -> dcinsideDesktop(uri, parts);
            case "m.dcinside.com", "dcinside.com", "www.dcinside.com" -> dcinsideMobile(parts);
            case "theqoo.net", "www.theqoo.net", "m.theqoo.net" -> boardAndPost(SourceSite.THEQOO, parts, true);
            case "instiz.net", "www.instiz.net", "m.instiz.net" -> boardAndPost(SourceSite.INSTIZ, parts, false);
            case "bbs.ruliweb.com", "m.ruliweb.com", "ruliweb.com", "www.ruliweb.com" -> ruliweb(parts);
            case "fmkorea.com", "www.fmkorea.com", "m.fmkorea.com" -> boardAndPost(SourceSite.FMKOREA, parts, true);
            default -> null;
        });
    }

    /** PC에서 열 주소 */
    public String desktopUrl() {
        return switch (site) {
            // 마이너 갤러리 글도 일반 주소로 연다. 디시가 /mgallery 주소로 옮겨 준다(302)
            case DCINSIDE -> "https://gall.dcinside.com/board/view/?id=" + subforum + "&no=" + postId;
            case DCINSIDE_MINI -> "https://gall.dcinside.com/mini/board/view/?id=" + subforum + "&no=" + postId;
            case THEQOO -> "https://theqoo.net/" + boardPath() + postId;
            case INSTIZ -> "https://www.instiz.net/" + subforum + "/" + postId;
            // 주소 앞의 분류(community, best 등)는 아무 값이어도 같은 글이 열린다
            case RULIWEB -> "https://bbs.ruliweb.com/community/board/" + subforum + "/read/" + postId;
            case FMKOREA -> "https://www.fmkorea.com/" + boardPath() + postId;
        };
    }

    /** 모바일에서 열 주소. 한 주소로 PC·모바일을 다 보여 주는 사이트는 desktopUrl과 같다 */
    public String mobileUrl() {
        return switch (site) {
            case DCINSIDE -> "https://m.dcinside.com/board/" + subforum + "/" + postId;
            case DCINSIDE_MINI -> "https://m.dcinside.com/mini/" + subforum + "/" + postId;
            case RULIWEB -> "https://m.ruliweb.com/community/board/" + subforum + "/read/" + postId;
            // 인스티즈는 m. 주소가 404다
            default -> desktopUrl();
        };
    }

    /** 게시판 목록 주소. 게시판을 모르면 empty */
    public Optional<String> boardUrl() {
        if (subforum == null) {
            return Optional.empty();
        }
        return Optional.of(switch (site) {
            case DCINSIDE -> "https://gall.dcinside.com/board/lists/?id=" + subforum;
            case DCINSIDE_MINI -> "https://gall.dcinside.com/mini/board/lists/?id=" + subforum;
            case THEQOO -> "https://theqoo.net/" + subforum;
            case INSTIZ -> "https://www.instiz.net/" + subforum;
            case RULIWEB -> "https://bbs.ruliweb.com/community/board/" + subforum;
            case FMKOREA -> "https://www.fmkorea.com/" + subforum;
        });
    }

    private String boardPath() {
        return subforum == null ? "" : subforum + "/";
    }

    /** gall.dcinside.com/board/view?id=ID&no=N, /mgallery/board/view?..., /mini/board/view?... */
    private static SourcePost dcinsideDesktop(URI uri, String[] parts) {
        String path = String.join("/", parts);
        SourceSite site = switch (path) {
            case "board/view", "mgallery/board/view" -> SourceSite.DCINSIDE;
            case "mini/board/view" -> SourceSite.DCINSIDE_MINI;
            default -> null;
        };
        String id = queryParam(uri, "id");
        String no = queryParam(uri, "no");
        return site != null && token(id) && digits(no) ? new SourcePost(site, id, no) : null;
    }

    /** m.dcinside.com/board/ID/N, /mini/ID/N. m.을 지운 dcinside.com 주소(예전 정규화가 저장한 값)도 받는다 */
    private static SourcePost dcinsideMobile(String[] parts) {
        if (parts.length != 3 || !token(parts[1]) || !digits(parts[2])) {
            return null;
        }
        return switch (parts[0]) {
            case "board" -> new SourcePost(SourceSite.DCINSIDE, parts[1], parts[2]);
            case "mini" -> new SourcePost(SourceSite.DCINSIDE_MINI, parts[1], parts[2]);
            default -> null;
        };
    }

    /**
     * 게시판/글 id 모양(theqoo.net/hot/123). shortForm이면 글 id만 있는 짧은 주소(theqoo.net/123)도 받는다.
     * 게시판 조각이 숫자만이면 받지 않는다(짧은 주소의 뒤 조각일 수 있다)
     */
    private static SourcePost boardAndPost(SourceSite site, String[] parts, boolean shortForm) {
        if (parts.length == 2 && token(parts[0]) && !digits(parts[0]) && digits(parts[1])) {
            return new SourcePost(site, parts[0], parts[1]);
        }
        if (shortForm && parts.length == 1 && digits(parts[0])) {
            return new SourcePost(site, null, parts[0]);
        }
        return null;
    }

    /** {분류}/board/{게시판 id}/read/{글 id}. 분류는 저장하지 않는다 */
    private static SourcePost ruliweb(String[] parts) {
        if (parts.length == 5 && token(parts[0]) && parts[1].equals("board") && digits(parts[2])
                && parts[3].equals("read") && digits(parts[4])) {
            return new SourcePost(SourceSite.RULIWEB, parts[2], parts[4]);
        }
        return null;
    }

    private static URI toUri(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(url.strip());
            String scheme = uri.getScheme();
            if (uri.getHost() == null || scheme == null
                    || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
                return null;
            }
            return uri;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 경로 조각. 앞뒤의 / 하나씩은 지운다. 빈 조각(//)이 있으면 그대로 남아 규칙에 맞지 않는다 */
    private static String[] segments(URI uri) {
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if (path.startsWith("/")) {
            path = path.substring(1);
        }
        if (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path.isEmpty() ? new String[0] : path.split("/", -1);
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
}
