package com.trendizm.backend.lookup.application.port.in.lib;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourceSubforumRulesTest {

    @Test
    @DisplayName("사이트별 제목 형식으로 게시판 이름을 자른다(디시 일반·마이너·미니, 더쿠, 인스티즈, 루리웹, 에펨)")
    void 사이트별_이름() {
        assertThat(SourceSubforumRules.subforumName(URI.create("https://gall.dcinside.com/board/lists/?id=dcbest"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드")).contains("실시간 베스트 갤러리");
        // 일반 주소로 열면 디시가 마이너 갤러리 주소로 옮겨 준다. 최종 주소의 호스트만 본다
        assertThat(SourceSubforumRules.subforumName(
                URI.create("https://gall.dcinside.com/mgallery/board/lists/?id=bravegirls0409"),
                "브브걸 마이너 갤러리 - 커뮤니티 포털 디시인사이드")).contains("브브걸 마이너 갤러리");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://gall.dcinside.com/mini/board/lists/?id=mz"),
                "MZ세대 미니 갤러리 - 커뮤니티 포털 디시인사이드")).contains("MZ세대 미니 갤러리");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://theqoo.net/square"), "더쿠 - 스퀘어"))
                .contains("스퀘어");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.instiz.net/name"), "일상 | 인스티즈(instiz)"))
                .contains("일상");
        assertThat(SourceSubforumRules.subforumName(
                URI.create("https://bbs.ruliweb.com/community/board/300143"), "유게 잡담 커뮤니티 | 루리웹"))
                .contains("유게 잡담 커뮤니티");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.fmkorea.com/best"), "포텐 터짐 최신순 - 에펨코리아"))
                .contains("포텐 터짐 최신순");
    }

    @Test
    @DisplayName("커뮤니티 7곳의 실제 제목 형식으로 게시판 이름을 자른다")
    void 커뮤니티_이름() {
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.clien.net/service/board/park"), "클리앙 : 모두의공원"))
                .contains("모두의공원");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://mania.kr/g2/bbs/board.php?bo_table=nbatalk"),
                "NBA-Talk 게시판 - 매니아 커뮤니티")).contains("NBA-Talk 게시판");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://extmovie.com/movietalk"), "익스트림무비 - 영화수다"))
                .contains("영화수다");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.dogdrip.net/dogdrip"), "개드립 - DogDrip.Net 개드립"))
                .contains("개드립");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.inven.co.kr/board/lol/4625"),
                "리그오브레전드 인벤 LoL · e스포츠 이야기 게시판 - 리그오브레전드 인벤"))
                .contains("리그오브레전드 인벤 LoL · e스포츠 이야기 게시판");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://coolenjoy.net/bbs/jirum"), "지름/알뜰정보  페이지 | 쿨엔조이"))
                .contains("지름/알뜰정보");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://coolenjoy.net/bbs/jirum"), "지름/알뜰정보 2 페이지 | 쿨엔조이"))
                .contains("지름/알뜰정보");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.bobaedream.co.kr/list?code=freeb"),
                "자유게시판 | 보배드림 커뮤니티")).contains("자유게시판");
    }

    @Test
    @DisplayName("제목으로 사이트 형식을 알 수 없는 오늘의유머·웃긴대학·MLB파크는 규칙이 없어 게시판 페이지를 받지 않는다")
    void 규칙_없는_사이트() {
        assertThat(SourceSubforumRules.hasRule("https://www.todayhumor.co.kr/board/list.php?table=humorbest")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://web.humoruniv.com/board/humor/list.html?table=pds")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://mlbpark.donga.com/mp/b.php?b=bullpen")).isFalse();
        assertThat(SourceSubforumRules.hasRule("https://www.clien.net/service/board/park")).isTrue();
        assertThat(SourceSubforumRules.hasRule("https://gall.dcinside.com/board/lists/?id=dcbest")).isTrue();
        assertThat(SourceSubforumRules.subforumName(URI.create("https://web.humoruniv.com/board/humor/list.html?table=pds"),
                "웃긴자료")).isEmpty();
    }

    @Test
    @DisplayName("제목 형식이 다르거나 꼬리만 있거나, 최종 주소가 다른 사이트면 이름을 저장하지 않는다")
    void 이름_실패() {
        URI gall = URI.create("https://gall.dcinside.com/board/lists/?id=dcbest");
        assertThat(SourceSubforumRules.subforumName(gall, "로그인")).isEmpty();
        assertThat(SourceSubforumRules.subforumName(gall, "")).isEmpty();
        assertThat(SourceSubforumRules.subforumName(gall, " - 커뮤니티 포털 디시인사이드")).isEmpty();
        assertThat(SourceSubforumRules.subforumName(URI.create("https://example.com/login"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드")).isEmpty();
        assertThat(SourceSubforumRules.subforumName(URI.create("https://theqoo.net/square"), "더쿠 - ")).isEmpty();
        assertThat(SourceSubforumRules.subforumName(URI.create("https://evil-dcinside.com/board/lists/?id=dcbest"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드")).isEmpty();
    }

    @Test
    @DisplayName("제목의 HTML 엔티티를 풀고 앞뒤 공백·NBSP를 지운 뒤 이름을 구한다")
    void 엔티티와_공백() {
        URI theqoo = URI.create("https://theqoo.net/square");
        assertThat(SourceSubforumRules.subforumName(theqoo, "  더쿠 - 스퀘어&amp;토크  "))
                .contains("스퀘어&토크");
        assertThat(SourceSubforumRules.subforumName(theqoo, "\u00A0더쿠 - 스퀘어\u00A0"))
                .contains("스퀘어");
        assertThat(SourceSubforumRules.subforumName(
                URI.create("https://gall.dcinside.com/board/lists/?id=dcbest"),
                "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드&#39;"))
                .isEmpty();
    }
}
