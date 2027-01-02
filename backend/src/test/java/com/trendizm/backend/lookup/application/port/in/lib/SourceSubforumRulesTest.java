package com.trendizm.backend.lookup.application.port.in.lib;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.lookup.domain.enums.SourceSite;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourceSubforumRulesTest {

    @Test
    @DisplayName("사이트별 제목 형식으로 게시판 이름을 자른다(디시 일반·마이너·미니, 더쿠, 인스티즈, 루리웹, 에펨)")
    void 사이트별_이름() {
        assertThat(name(URI.create("https://gall.dcinside.com/board/lists/?id=dcbest"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드")).contains("실시간 베스트 갤러리");
        // 일반 주소로 열면 디시가 마이너 갤러리 주소로 옮겨 준다. 최종 주소의 호스트만 본다
        assertThat(name(
                URI.create("https://gall.dcinside.com/mgallery/board/lists/?id=bravegirls0409"),
                "브브걸 마이너 갤러리 - 커뮤니티 포털 디시인사이드")).contains("브브걸 마이너 갤러리");
        assertThat(name(URI.create("https://gall.dcinside.com/mini/board/lists/?id=mz"),
                "MZ세대 미니 갤러리 - 커뮤니티 포털 디시인사이드")).contains("MZ세대 미니 갤러리");
        assertThat(name(URI.create("https://theqoo.net/square"), "더쿠 - 스퀘어"))
                .contains("스퀘어");
        assertThat(name(URI.create("https://www.instiz.net/name"), "일상 | 인스티즈(instiz)"))
                .contains("일상");
        assertThat(name(
                URI.create("https://bbs.ruliweb.com/community/board/300143"), "유게 잡담 커뮤니티 | 루리웹"))
                .contains("유게 잡담 커뮤니티");
        assertThat(name(URI.create("https://www.fmkorea.com/best"), "포텐 터짐 최신순 - 에펨코리아"))
                .contains("포텐 터짐 최신순");
    }

    @Test
    @DisplayName("커뮤니티 7곳의 실제 제목 형식으로 게시판 이름을 자른다")
    void 커뮤니티_이름() {
        assertThat(name(URI.create("https://www.clien.net/service/board/park"), "클리앙 : 모두의공원"))
                .contains("모두의공원");
        assertThat(name(URI.create("https://mania.kr/g2/bbs/board.php?bo_table=nbatalk"),
                "NBA-Talk 게시판 - 매니아 커뮤니티")).contains("NBA-Talk 게시판");
        assertThat(name(URI.create("https://extmovie.com/movietalk"), "익스트림무비 - 영화수다"))
                .contains("영화수다");
        assertThat(name(URI.create("https://www.dogdrip.net/dogdrip"), "개드립 - DogDrip.Net 개드립"))
                .contains("개드립");
        assertThat(name(URI.create("https://www.inven.co.kr/board/lol/4625"),
                "리그오브레전드 인벤 LoL · e스포츠 이야기 게시판 - 리그오브레전드 인벤"))
                .contains("리그오브레전드 인벤 LoL · e스포츠 이야기 게시판");
        assertThat(name(URI.create("https://coolenjoy.net/bbs/jirum"), "지름/알뜰정보  페이지 | 쿨엔조이"))
                .contains("지름/알뜰정보");
        assertThat(name(URI.create("https://coolenjoy.net/bbs/jirum"), "지름/알뜰정보 2 페이지 | 쿨엔조이"))
                .contains("지름/알뜰정보");
        assertThat(name(URI.create("https://www.bobaedream.co.kr/list?code=freeb"),
                "자유게시판 | 보배드림 커뮤니티")).contains("자유게시판");
    }

    @Test
    @DisplayName("게시판 목록 제목에 게시판 이름이 없는 오늘의유머·MLB파크, 서버에서 403인 뽐뿌·퀘이사존은 규칙이 없어 페이지를 받지 않는다")
    void 규칙_없는_사이트() {
        assertThat(SourceSubforumRules.hasRule("https://www.todayhumor.co.kr/board/list.php?table=humorbest")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://mlbpark.donga.com/mp/b.php?b=bullpen")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://www.ppomppu.co.kr/zboard/zboard.php?id=freeboard")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://quasarzone.com/bbs/qb_free")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://www.clien.net/service/board/park")).isTrue();
        assertThat(SourceSubforumRules.hasRule("https://gall.dcinside.com/board/lists/?id=dcbest")).isTrue();
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.PPOMPPU, "freeboard", "1"))).isEmpty();
    }

    @Test
    @DisplayName("게시판 목록 제목이 이름뿐인 웃긴대학은 제목을 그대로, 무코는 꼬리를 떼고 쓴다")
    void 제목_그대로() {
        assertThat(name(URI.create("https://web.humoruniv.com/board/humor/list.html?table=pds"), "웃긴자료"))
                .contains("웃긴자료");
        assertThat(name(URI.create("https://muko.kr/event"), "이벤트·나눔 - 무코")).contains("이벤트·나눔");
        assertThat(name(URI.create("https://muko.kr/free"), "무코")).isEmpty();
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.HUMORUNIV, "pds", "1")))
                .contains("https://web.humoruniv.com/board/humor/list.html?table=pds");
    }

    @Test
    @DisplayName("주소에 게시판이 없는 네이트판·블라인드는 글 페이지에서 게시판 id와 이름을 읽는다")
    void 글_페이지에서_게시판() {
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.NATEPANN, null, "375800668")))
                .contains("https://pann.nate.com/talk/375800668");
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.BLIND, null, "wyjr1qqg")))
                .contains("https://www.teamblind.com/kr/post/wyjr1qqg");

        String pann = "<a href=\"/talk/c20028\"  >엔터톡</a> ... <a href=\"/talk/c20008\">사랑</a>";
        assertThat(SourceSubforumRules.subforum(URI.create("https://pann.nate.com/talk/375800668"),
                "대체 1994년도에는 | 네이트 판", pann)).contains(new SourceSubforumRules.Found("c20028", "엔터톡"));
        assertThat(SourceSubforumRules.subforum(URI.create("https://www.teamblind.com/kr/post/wyjr1qqg"),
                "블라인드 | 부동산: 근데 진짜: 영끌이 있음??", ""))
                .contains(new SourceSubforumRules.Found("부동산", "부동산"));
    }

    @Test
    @DisplayName("무코는 게시판을 모르면 짧은 주소의 글 페이지를 받아, 옮겨 간 주소의 게시판과 제목의 게시판 이름을 읽는다")
    void 무코_글_페이지() {
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.MUKO, null, "21960432")))
                .contains("https://muko.kr/21960432");
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.MUKO, "event", "21960432")))
                .contains("https://muko.kr/event");
        assertThat(SourceSubforumRules.subforum(URI.create("https://muko.kr/event/21960432"),
                "[완] CGV - 나눔 - 이벤트·나눔 - 무코", "")).contains(new SourceSubforumRules.Found("event", "이벤트·나눔"));
        // 모아 보기로 옮겨 가면 게시판을 모른다
        assertThat(SourceSubforumRules.subforum(URI.create("https://muko.kr/all/21960432"), "글 - 커뮤니티 - 무코", ""))
                .isEmpty();
        // 게시판을 모르는 에펨 짧은 주소는 글 제목을 게시판 이름으로 읽을 수 있어서 받지 않는다
        assertThat(SourceSubforumRules.pageUrl(new SourcePost(SourceSite.FMKOREA, null, "10707897812"))).isEmpty();
    }

    @Test
    @DisplayName("네이트판·블라인드 글 페이지가 아니거나(로그인·삭제 안내) 형식이 다르면 게시판을 저장하지 않는다")
    void 글_페이지_실패() {
        String pann = "<a href=\"/talk/c20028\">엔터톡</a>";
        assertThat(SourceSubforumRules.subforum(URI.create("https://pann.nate.com/login"), "로그인 | 네이트 판", pann))
                .isEmpty();
        assertThat(SourceSubforumRules.subforum(URI.create("https://pann.nate.com/talk/1"), "제목 | 네이트 판", "<p>없음</p>"))
                .isEmpty();
        assertThat(SourceSubforumRules.subforum(URI.create("https://www.teamblind.com/kr/login"),
                "블라인드 | 부동산: 제목", "")).isEmpty();
        assertThat(SourceSubforumRules.subforum(URI.create("https://www.teamblind.com/kr/post/x"), "블라인드", ""))
                .isEmpty();
    }

    private static Optional<String> name(URI uri, String title) {
        return SourceSubforumRules.subforum(uri, title, "").map(SourceSubforumRules.Found::name);
    }

    @Test
    @DisplayName("제목 형식이 다르거나 꼬리만 있거나, 최종 주소가 다른 사이트면 이름을 저장하지 않는다")
    void 이름_실패() {
        URI gall = URI.create("https://gall.dcinside.com/board/lists/?id=dcbest");
        assertThat(name(gall, "로그인")).isEmpty();
        assertThat(name(gall, "")).isEmpty();
        assertThat(name(gall, " - 커뮤니티 포털 디시인사이드")).isEmpty();
        assertThat(name(URI.create("https://example.com/login"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드")).isEmpty();
        assertThat(name(URI.create("https://theqoo.net/square"), "더쿠 - ")).isEmpty();
        assertThat(name(URI.create("https://evil-dcinside.com/board/lists/?id=dcbest"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드")).isEmpty();
    }

    @Test
    @DisplayName("제목의 HTML 엔티티를 풀고 앞뒤 공백·NBSP를 지운 뒤 이름을 구한다")
    void 엔티티와_공백() {
        URI theqoo = URI.create("https://theqoo.net/square");
        assertThat(name(theqoo, "  더쿠 - 스퀘어&amp;토크  "))
                .contains("스퀘어&토크");
        assertThat(name(theqoo, "\u00A0더쿠 - 스퀘어\u00A0"))
                .contains("스퀘어");
        assertThat(name(
                URI.create("https://gall.dcinside.com/board/lists/?id=dcbest"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드&#39;"))
                .isEmpty();
    }
}
