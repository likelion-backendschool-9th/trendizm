package com.trendizm.backend.lookup.application.port.in.lib;

import com.trendizm.backend.global.web.MetaImageParser;
import com.trendizm.backend.lookup.domain.enums.SourceSite;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 출처 글의 게시판 이름을 구하는 규칙. DB와 외부 접속을 쓰지 않는다.
 * - 받을 페이지(pageUrl): 게시판을 아는 글은 게시판 목록 페이지(SourcePost.boardUrl), 게시판을 모르는 네이트판·블라인드·무코는
 *   글 페이지. 규칙이 없는 사이트는 받지 않는다.
 * - 받은 페이지(subforum): 최종 주소의 호스트로 사이트를 고르고, 그 사이트의 규칙으로 이름(글 페이지면 게시판 id도)을 읽는다.
 *   사이트마다 한 항목이라 새 사이트는 항목과 테스트만 더하면 된다. 로그인·오류 페이지처럼 형식이 맞지 않으면 empty다.
 */
public final class SourceSubforumRules {

    private static final Pattern INVEN_TITLE = Pattern.compile("(.+) - [^-]+ 인벤");
    private static final Pattern COOLENJOY_TITLE = Pattern.compile("(.+?)(?:\\s+(?:\\d+\\s+)?페이지)? \\| 쿨엔조이");
    /** 네이트판 글 페이지의 톡톡 카테고리 링크. 글 위 위치 표시에 가장 먼저 나온다. 예: href="/talk/c20028"  >엔터톡 */
    private static final Pattern NATEPANN_CATEGORY = Pattern.compile("href=\"/talk/(c[0-9]{1,20})\"\\s*>([^<]+)<");
    private static final Pattern NATEPANN_POST_PATH = Pattern.compile("/talk/[0-9]+/?");
    /** 무코 글 페이지 제목. 예: "[완] CGV 나눔 - 이벤트·나눔 - 무코". 글 제목에 " - "가 있어도 마지막 조각을 게시판으로 본다 */
    private static final Pattern MUKO_POST_TITLE = Pattern.compile(".+ - (.+?) - 무코", Pattern.DOTALL);
    /** 블라인드 글 페이지 제목. 예: "블라인드 | 부동산: 근데 진짜 영끌이 있음??" */
    private static final Pattern BLIND_TITLE = Pattern.compile("블라인드 \\| ([^:]+?): .*", Pattern.DOTALL);

    private static final List<SiteRule> SITES = List.of(
            board("dcinside.com", title -> stripSuffix(title, " - 커뮤니티 포털 디시인사이드")),
            board("theqoo.net", title -> stripPrefix(title, "더쿠 - ")),
            board("instiz.net", title -> stripSuffix(title, " | 인스티즈(instiz)")),
            board("ruliweb.com", title -> stripSuffix(title, " | 루리웹")),
            board("fmkorea.com", title -> stripSuffix(title, " - 에펨코리아")),
            board("clien.net", title -> stripPrefix(title, "클리앙 : ")),
            board("mania.kr", title -> stripSuffix(title, " - 매니아 커뮤니티")),
            board("extmovie.com", title -> stripPrefix(title, "익스트림무비 - ")),
            board("dogdrip.net", title -> stripSuffix(title, " - DogDrip.Net 개드립")),
            // 예: "리그오브레전드 인벤 LoL · e스포츠 이야기 게시판 - 리그오브레전드 인벤"
            board("inven.co.kr", title -> firstGroup(title, INVEN_TITLE)),
            // 예: "지름/알뜰정보  페이지 | 쿨엔조이". 쪽 번호가 들어가기도 한다
            board("coolenjoy.net", title -> firstGroup(title, COOLENJOY_TITLE)),
            board("bobaedream.co.kr", title -> stripSuffix(title, " | 보배드림 커뮤니티")),
            new SiteRule(siteHost("muko.kr"), SourceSubforumRules::muko),
            // 게시판 목록 제목이 게시판 이름뿐이다(예: "웃긴자료"). 없는 게시판은 제목 없는 오류 문구가 와서 empty다
            board("humoruniv.com", SourceSubforumRules::visibleName),
            new SiteRule(siteHost("pann.nate.com"), SourceSubforumRules::natePann),
            new SiteRule(siteHost("teamblind.com"), SourceSubforumRules::blind));
    // 오늘의유머("오늘의유머 - ")·MLB파크(사이트 문구만)는 게시판 목록 제목에 게시판 이름이 없어서 규칙을 두지 않는다.
    // 뽐뿌·퀘이사존은 서버에서 접속하면 403이라 규칙을 두지 않는다

    /**
     * 게시판을 모르면 글 페이지에서 읽는 사이트. 주소에 게시판이 없는 네이트판·블라인드와, 짧은 주소(/N)·모아 보기(/all/N)로
     * 등록되는 무코다. 다른 사이트의 짧은 주소는 글 페이지 제목을 게시판 이름으로 잘못 읽을 수 있어서 넣지 않는다
     */
    private static final Set<SourceSite> POST_PAGE_SITES = Set.of(SourceSite.NATEPANN, SourceSite.BLIND, SourceSite.MUKO);

    private SourceSubforumRules() {
    }

    /** 페이지에서 읽은 게시판. subforum은 글 페이지에서 게시판 id까지 읽었을 때만 있다(게시판 목록 페이지면 null) */
    public record Found(String subforum, String name) {
    }

    /** 게시판 이름을 구하려고 받을 페이지. 받아도 이름을 구할 규칙이 없으면 empty */
    public static Optional<String> pageUrl(SourcePost post) {
        Optional<String> page = post.boardUrl();
        if (page.isEmpty() && POST_PAGE_SITES.contains(post.site())) {
            page = Optional.of(post.desktopUrl());
        }
        return page.filter(SourceSubforumRules::hasRule);
    }

    /**
     * 받은 페이지의 최종 주소(리다이렉트 뒤)·{@code <title>}·본문으로 게시판을 구한다.
     * 최종 주소의 호스트가 그 사이트가 아니거나, 페이지가 그 사이트의 형식과 맞지 않으면 empty다
     * (로그인·오류 페이지의 제목을 저장하지 않기 위해서).
     */
    public static Optional<Found> subforum(URI finalUri, String title, String html) {
        if (finalUri == null || title == null) {
            return Optional.empty();
        }
        String host = finalUri.getHost() == null ? "" : finalUri.getHost().toLowerCase(Locale.ROOT);
        String decoded = stripEdges(MetaImageParser.decode(title));
        if (decoded.isEmpty()) {
            return Optional.empty();
        }
        Page page = new Page(finalUri, decoded, html == null ? "" : html);
        for (SiteRule site : SITES) {
            if (site.pageHost().test(host)) {
                return site.read().apply(page);
            }
        }
        return Optional.empty();
    }

    /** 이 주소의 사이트에 게시판 이름 규칙이 있는지. 없으면 페이지를 받아도 이름을 구할 수 없다 */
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

    /** 게시판 목록 페이지 제목에서 이름을 자르는 규칙 */
    private static SiteRule board(String domain, Function<String, Optional<String>> name) {
        return new SiteRule(siteHost(domain), page -> name.apply(page.title()).map(found -> new Found(null, found)));
    }

    /** 글 페이지 본문의 첫 톡톡 카테고리 링크. 글 페이지가 아니면(로그인·삭제 안내로 옮겨 감) empty */
    private static Optional<Found> natePann(Page page) {
        if (!NATEPANN_POST_PATH.matcher(page.uri().getRawPath() == null ? "" : page.uri().getRawPath()).matches()) {
            return Optional.empty();
        }
        Matcher matcher = NATEPANN_CATEGORY.matcher(page.html());
        if (!matcher.find()) {
            return Optional.empty();
        }
        String id = matcher.group(1);
        return visibleName(MetaImageParser.decode(matcher.group(2))).map(name -> new Found(id, name));
    }

    /**
     * 무코. 글 페이지(짧은 주소가 옮겨 간 /{게시판}/{글 번호})면 최종 주소의 게시판과 제목의 게시판 이름을,
     * 게시판 목록 페이지(/{게시판})면 제목에서 이름만 읽는다
     */
    private static Optional<Found> muko(Page page) {
        Optional<SourcePost> post = SourcePost.parse(page.uri().toString()).filter(found -> found.site() == SourceSite.MUKO);
        if (post.isPresent()) {
            // 모아 보기(/all/N)에 머물면 게시판을 모른다. 글 제목을 게시판 이름으로 읽지 않는다
            String subforum = post.get().subforum();
            return subforum == null ? Optional.empty()
                    : firstGroup(page.title(), MUKO_POST_TITLE).map(name -> new Found(subforum, name));
        }
        return stripSuffix(page.title(), " - 무코").map(name -> new Found(null, name));
    }

    /** 글 페이지 제목의 채널 이름. 채널 주소(/kr/topics/{이름})도 이름으로 만들어서 id와 이름이 같다 */
    private static Optional<Found> blind(Page page) {
        String path = page.uri().getRawPath() == null ? "" : page.uri().getRawPath();
        if (!path.startsWith("/kr/post/")) {
            return Optional.empty();
        }
        return firstGroup(page.title(), BLIND_TITLE).map(name -> new Found(name, name));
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
     * @param read 받은 페이지에서 게시판을 읽음
     */
    private record SiteRule(Predicate<String> pageHost, Function<Page, Optional<Found>> read) {
    }

    /** 받은 페이지. title은 디코딩·공백 제거를 마친 값이다 */
    private record Page(URI uri, String title, String html) {
    }
}
