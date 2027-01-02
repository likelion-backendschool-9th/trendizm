package com.trendizm.backend.lookup.domain.vo;

import com.trendizm.backend.lookup.domain.enums.SourceSite;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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
 * @param subforum 게시판 id. 짧은 주소처럼 게시판을 모르면 null. postIdPerSubforum인 사이트는 늘 있다.
 *                 네이트판·블라인드(주소에 게시판이 없음)와 무코 짧은 주소는 문서를 만든 뒤 글 페이지에서 읽어 채운다(Meme.fillSourceSubforum).
 *                 블라인드 채널처럼 한글일 수 있다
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
            case "clien.net", "www.clien.net", "m.clien.net" -> clien(parts);
            case "pann.nate.com", "m.pann.nate.com" -> natePann(parts);
            case "todayhumor.co.kr", "www.todayhumor.co.kr" ->
                    queryPost(SourceSite.TODAYHUMOR, uri, parts, "board/view.php", "table", "no");
            case "m.todayhumor.co.kr" -> queryPost(SourceSite.TODAYHUMOR, uri, parts, "view.php", "table", "no");
            case "web.humoruniv.com" ->
                    queryPost(SourceSite.HUMORUNIV, uri, parts, "board/humor/read.html", "table", "number");
            case "m.humoruniv.com" -> queryPost(SourceSite.HUMORUNIV, uri, parts, "board/read.html", "table", "number");
            case "mlbpark.donga.com" -> mlbpark(uri, parts);
            case "mania.kr", "www.mania.kr" ->
                    queryPost(SourceSite.NBAMANIA, uri, parts, "g2/bbs/board.php", "bo_table", "wr_id");
            case "extmovie.com", "www.extmovie.com" -> boardAndPost(SourceSite.EXTMOVIE, parts, true);
            case "dogdrip.net", "www.dogdrip.net" -> boardAndPost(SourceSite.DOGDRIP, parts, true);
            case "inven.co.kr", "www.inven.co.kr", "m.inven.co.kr" -> inven(uri, parts);
            case "coolenjoy.net", "www.coolenjoy.net" -> coolenjoy(uri, parts);
            case "bobaedream.co.kr", "www.bobaedream.co.kr" -> bobaedreamDesktop(uri, parts);
            case "m.bobaedream.co.kr" -> bobaedreamMobile(parts);
            case "teamblind.com", "www.teamblind.com" -> blind(parts);
            case "muko.kr", "www.muko.kr" -> muko(uri, parts);
            case "quasarzone.com", "www.quasarzone.com" -> quasarzone(parts);
            case "ppomppu.co.kr", "www.ppomppu.co.kr" ->
                    queryPost(SourceSite.PPOMPPU, uri, parts, "zboard/view.php", "id", "no");
            case "m.ppomppu.co.kr" -> queryPost(SourceSite.PPOMPPU, uri, parts, "new/bbs_view.php", "id", "no");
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
            case CLIEN -> "https://www.clien.net/service/board/" + subforum + "/" + postId;
            case NATEPANN -> "https://pann.nate.com/talk/" + postId;
            case TODAYHUMOR -> "https://www.todayhumor.co.kr/board/view.php?table=" + subforum + "&no=" + postId;
            case HUMORUNIV -> "https://web.humoruniv.com/board/humor/read.html?table=" + subforum + "&number=" + postId;
            // 열 때마다 서버가 sig를 붙여 옮겨 준다(302)
            case MLBPARK -> "https://mlbpark.donga.com/mp/b.php?m=view&b=" + subforum + "&id=" + postId;
            case NBAMANIA -> "https://mania.kr/g2/bbs/board.php?bo_table=" + subforum + "&wr_id=" + postId;
            case EXTMOVIE -> "https://extmovie.com/" + boardPath() + postId;
            case DOGDRIP -> "https://www.dogdrip.net/" + boardPath() + postId;
            // 게임 이름 조각을 몰라도 열리는 주소. 인벤이 /board/{게임}/{come_idx}/{글} 주소로 옮겨 준다(302)
            case INVEN -> "https://www.inven.co.kr/board/powerbbs.php?come_idx=" + subforum + "&l=" + postId;
            case COOLENJOY -> "https://coolenjoy.net/bbs/" + subforum + "/" + postId;
            case BOBAEDREAM -> "https://www.bobaedream.co.kr/view?code=" + subforum + "&No=" + postId;
            case BLIND -> "https://www.teamblind.com/kr/post/" + postId;
            case MUKO -> "https://muko.kr/" + boardPath() + postId;
            case QUASARZONE -> "https://quasarzone.com/bbs/" + subforum + "/views/" + postId;
            case PPOMPPU -> "https://www.ppomppu.co.kr/zboard/view.php?id=" + subforum + "&no=" + postId;
        };
    }

    /** 모바일에서 열 주소. 한 주소로 PC·모바일을 다 보여 주는 사이트는 desktopUrl과 같다 */
    public String mobileUrl() {
        return switch (site) {
            case DCINSIDE -> "https://m.dcinside.com/board/" + subforum + "/" + postId;
            case DCINSIDE_MINI -> "https://m.dcinside.com/mini/" + subforum + "/" + postId;
            case RULIWEB -> "https://m.ruliweb.com/community/board/" + subforum + "/read/" + postId;
            case CLIEN -> "https://m.clien.net/service/board/" + subforum + "/" + postId;
            case NATEPANN -> "https://m.pann.nate.com/talk/" + postId;
            case TODAYHUMOR -> "https://m.todayhumor.co.kr/view.php?table=" + subforum + "&no=" + postId;
            case HUMORUNIV -> "https://m.humoruniv.com/board/read.html?table=" + subforum + "&number=" + postId;
            case INVEN -> "https://m.inven.co.kr/board/powerbbs.php?come_idx=" + subforum + "&l=" + postId;
            // PC 주소를 아이폰으로 열어도 모바일로 옮겨 주지 않는다
            case BOBAEDREAM -> "https://m.bobaedream.co.kr/board/bbs_view/" + subforum + "/" + postId;
            case PPOMPPU -> "https://m.ppomppu.co.kr/new/bbs_view.php?id=" + subforum + "&no=" + postId;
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
            case CLIEN -> "https://www.clien.net/service/board/" + subforum;
            case TODAYHUMOR -> "https://www.todayhumor.co.kr/board/list.php?table=" + subforum;
            case HUMORUNIV -> "https://web.humoruniv.com/board/humor/list.html?table=" + subforum;
            case MLBPARK -> "https://mlbpark.donga.com/mp/b.php?b=" + subforum;
            case NBAMANIA -> "https://mania.kr/g2/bbs/board.php?bo_table=" + subforum;
            case EXTMOVIE -> "https://extmovie.com/" + subforum;
            case DOGDRIP -> "https://www.dogdrip.net/" + subforum;
            case INVEN -> "https://www.inven.co.kr/board/powerbbs.php?come_idx=" + subforum;
            case COOLENJOY -> "https://coolenjoy.net/bbs/" + subforum;
            case BOBAEDREAM -> "https://www.bobaedream.co.kr/list?code=" + subforum;
            case NATEPANN -> "https://pann.nate.com/talk/" + subforum;
            // 채널 이름이 한글이라 주소에 넣을 때 인코딩한다
            case BLIND -> "https://www.teamblind.com/kr/topics/"
                    + URLEncoder.encode(subforum, StandardCharsets.UTF_8).replace("+", "%20");
            case MUKO -> "https://muko.kr/" + subforum;
            case QUASARZONE -> "https://quasarzone.com/bbs/" + subforum;
            case PPOMPPU -> "https://www.ppomppu.co.kr/zboard/zboard.php?id=" + subforum;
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

    /** service/board/{게시판}/{글 번호}. PC·모바일 같은 경로 */
    private static SourcePost clien(String[] parts) {
        if (parts.length == 4 && parts[0].equals("service") && parts[1].equals("board") && token(parts[2])
                && digits(parts[3])) {
            return new SourcePost(SourceSite.CLIEN, parts[2], parts[3]);
        }
        return null;
    }

    /** talk/{글 번호}. PC·모바일 같은 경로 */
    private static SourcePost natePann(String[] parts) {
        return parts.length == 2 && parts[0].equals("talk") && digits(parts[1])
                ? new SourcePost(SourceSite.NATEPANN, null, parts[1]) : null;
    }

    /** 경로가 path이고 쿼리에 게시판(boardParam)·글 번호(postParam)가 있는 주소. 예: board/view.php?table=X&no=N */
    private static SourcePost queryPost(SourceSite site, URI uri, String[] parts, String path, String boardParam,
            String postParam) {
        if (!String.join("/", parts).equals(path)) {
            return null;
        }
        String board = queryParam(uri, boardParam);
        String post = queryParam(uri, postParam);
        return token(board) && digits(post) ? new SourcePost(site, board, post) : null;
    }

    /** mp/b.php?b=게시판&id=글 번호. m이 있으면 view일 때만(목록·쓰기 주소가 아님). sig 등 다른 쿼리는 버린다 */
    private static SourcePost mlbpark(URI uri, String[] parts) {
        String mode = queryParam(uri, "m");
        if (mode != null && !mode.equals("view")) {
            return null;
        }
        return queryPost(SourceSite.MLBPARK, uri, parts, "mp/b.php", "b", "id");
    }

    /** board/{게임}/{come_idx}/{글 번호} 또는 board/powerbbs.php?come_idx=&l=. PC·모바일 같은 모양 */
    private static SourcePost inven(URI uri, String[] parts) {
        if (parts.length == 4 && parts[0].equals("board") && token(parts[1]) && digits(parts[2]) && digits(parts[3])) {
            return new SourcePost(SourceSite.INVEN, parts[2], parts[3]);
        }
        String board = queryParam(uri, "come_idx");
        String post = queryParam(uri, "l");
        return String.join("/", parts).equals("board/powerbbs.php") && digits(board) && digits(post)
                ? new SourcePost(SourceSite.INVEN, board, post) : null;
    }

    /** bbs/{게시판}/{글 번호} 또는 그누보드 기본 주소 bbs/board.php?bo_table=&wr_id= */
    private static SourcePost coolenjoy(URI uri, String[] parts) {
        if (parts.length == 3 && parts[0].equals("bbs") && token(parts[1]) && !parts[1].equals("board")
                && digits(parts[2])) {
            return new SourcePost(SourceSite.COOLENJOY, parts[1], parts[2]);
        }
        return queryPost(SourceSite.COOLENJOY, uri, parts, "bbs/board.php", "bo_table", "wr_id");
    }

    /** view?code=게시판&No=글 번호 */
    private static SourcePost bobaedreamDesktop(URI uri, String[] parts) {
        return queryPost(SourceSite.BOBAEDREAM, uri, parts, "view", "code", "No");
    }

    /** board/bbs_view/{게시판}/{글 번호} */
    private static SourcePost bobaedreamMobile(String[] parts) {
        if (parts.length == 4 && parts[0].equals("board") && parts[1].equals("bbs_view") && token(parts[2])
                && digits(parts[3])) {
            return new SourcePost(SourceSite.BOBAEDREAM, parts[2], parts[3]);
        }
        return null;
    }

    /** kr/post/{제목}-{글 id} 또는 kr/post/{글 id}. 글 id는 마지막 - 뒤다 */
    private static SourcePost blind(String[] parts) {
        if (parts.length != 3 || !parts[0].equals("kr") || !parts[1].equals("post")) {
            return null;
        }
        String id = parts[2].substring(parts[2].lastIndexOf('-') + 1);
        return token(id) ? new SourcePost(SourceSite.BLIND, null, id) : null;
    }

    /** 여러 게시판 글을 모아 보여 주는 무코 주소 조각. 실제 게시판이 아니라 게시판으로 저장하지 않는다 */
    private static final Set<String> MUKO_COLLECTIONS = Set.of("all", "hot", "index");

    /** {게시판}/{글 번호}, {글 번호}, index.php?mid=&document_srl=. 모아 보기(all, hot)는 게시판을 모르는 것으로 둔다 */
    private static SourcePost muko(URI uri, String[] parts) {
        String board;
        String post;
        if (parts.length == 2 && token(parts[0]) && !digits(parts[0]) && digits(parts[1])) {
            board = parts[0];
            post = parts[1];
        } else if (parts.length == 1 && digits(parts[0])) {
            board = null;
            post = parts[0];
        } else if ((parts.length == 0 || String.join("/", parts).equals("index.php"))
                && digits(queryParam(uri, "document_srl"))) {
            board = token(queryParam(uri, "mid")) ? queryParam(uri, "mid") : null;
            post = queryParam(uri, "document_srl");
        } else {
            return null;
        }
        if (board != null && MUKO_COLLECTIONS.contains(board)) {
            board = null;
        }
        return new SourcePost(SourceSite.MUKO, board, post);
    }

    /** bbs/{게시판}/views/{글 번호}. PC·모바일 같은 주소 */
    private static SourcePost quasarzone(String[] parts) {
        if (parts.length == 4 && parts[0].equals("bbs") && token(parts[1]) && parts[2].equals("views")
                && digits(parts[3])) {
            return new SourcePost(SourceSite.QUASARZONE, parts[1], parts[3]);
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
