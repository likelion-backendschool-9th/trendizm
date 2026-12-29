package com.trendizm.backend.lookup.application.port.in.lib;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourceSubforumRulesTest {

    @Test
    @DisplayName("디시 일반·마이너·미니·모바일형 글 주소로 게시판 목록 주소를 만들고, 제목 꼬리를 잘라 이름을 구한다")
    void 디시() {
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/board/view?id=dcbest&no=118482"))
                .contains("https://gall.dcinside.com/board/lists/?id=dcbest");
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/mgallery/board/view?id=bravegirls0409&no=754992"))
                .contains("https://gall.dcinside.com/mgallery/board/lists/?id=bravegirls0409");
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/mini/board/view?id=mz&no=1"))
                .contains("https://gall.dcinside.com/mini/board/lists/?id=mz");
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/board/view?no=118482&id=dcbest"))
                .contains("https://gall.dcinside.com/board/lists/?id=dcbest");
        // 모바일 글 주소(정규화한 저장값, #341)는 규칙이 없다. 규칙이 있는 사이트라서 리다이렉트 주소로 다시 찾는다(서비스)
        assertThat(SourceSubforumRules.subforumUrl("https://m.dcinside.com/board/extra/65914")).isEmpty();
        assertThat(SourceSubforumRules.knownSite("https://m.dcinside.com/board/extra/65914")).isTrue();
        // 301 Location은 끝에 /가 붙은 데스크톱 글 주소다
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/mgallery/board/view/?id=neologism&no=189"))
                .contains("https://gall.dcinside.com/mgallery/board/lists/?id=neologism");

        URI gall = URI.create("https://gall.dcinside.com/board/lists/?id=dcbest");
        assertThat(SourceSubforumRules.subforumName(gall, "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드"))
                .contains("실시간 베스트 갤러리");
        assertThat(SourceSubforumRules.subforumName(
                URI.create("https://gall.dcinside.com/mgallery/board/lists/?id=bravegirls0409"),
                "브브걸 마이너 갤러리 - 커뮤니티 포털 디시인사이드"))
                .contains("브브걸 마이너 갤러리");
        assertThat(SourceSubforumRules.subforumName(
                URI.create("https://gall.dcinside.com/mini/board/lists/?id=mz"),
                "MZ세대 미니 갤러리 - 커뮤니티 포털 디시인사이드"))
                .contains("MZ세대 미니 갤러리");
    }

    @Test
    @DisplayName("더쿠·인스티즈·루리웹·에펨 글 주소로 게시판 주소를 만들고 사이트별 제목 형식으로 이름을 자른다")
    void 다른_사이트() {
        assertThat(SourceSubforumRules.subforumUrl("https://theqoo.net/square/1246892330"))
                .contains("https://theqoo.net/square");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://theqoo.net/square"), "더쿠 - 스퀘어"))
                .contains("스퀘어");

        assertThat(SourceSubforumRules.subforumUrl("https://instiz.net/name/15047599"))
                .contains("https://www.instiz.net/name");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.instiz.net/name"), "일상 | 인스티즈(instiz)"))
                .contains("일상");

        assertThat(SourceSubforumRules.subforumUrl("https://bbs.ruliweb.com/community/board/300143/read/35084831"))
                .contains("https://bbs.ruliweb.com/community/board/300143");
        assertThat(SourceSubforumRules.subforumUrl("https://bbs.ruliweb.com/etcs/board/10/read/20"))
                .contains("https://bbs.ruliweb.com/etcs/board/10");
        // 모바일 글 주소는 정규화로 m.이 빠진 ruliweb.com으로 온다
        assertThat(SourceSubforumRules.subforumUrl("https://ruliweb.com/community/board/300143/read/35084831"))
                .contains("https://bbs.ruliweb.com/community/board/300143");
        assertThat(SourceSubforumRules.subforumName(
                URI.create("https://bbs.ruliweb.com/community/board/300143"), "유게 잡담 커뮤니티 | 루리웹"))
                .contains("유게 잡담 커뮤니티");

        assertThat(SourceSubforumRules.subforumUrl("https://fmkorea.com/best/1106290021"))
                .contains("https://www.fmkorea.com/best");
        assertThat(SourceSubforumRules.subforumName(URI.create("https://www.fmkorea.com/best"), "포텐 터짐 최신순 - 에펨코리아"))
                .contains("포텐 터짐 최신순");
    }

    @Test
    @DisplayName("에펨 짧은 주소와 규칙 없는 사이트, 허용하지 않는 게시판 id는 게시판 주소가 없다")
    void 규칙_없음() {
        assertThat(SourceSubforumRules.subforumUrl("https://fmkorea.com/1683715557")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://youtube.com/watch?v=-1l5RXL9oag")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://82cook.com/entiz/read.php?num=1")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/board/view?id=dc best&no=1")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://gall.dcinside.com/board/view?id=dc/best&no=1")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://theqoo.net/sq uare/1")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://fmkorea.com/be st/1")).isEmpty();
        assertThat(SourceSubforumRules.subforumUrl("https://fmkorea.com/123/456")).isEmpty();
        // 리다이렉트 주소로 다시 찾는 것은 규칙이 있는 사이트만이다
        assertThat(SourceSubforumRules.knownSite("https://youtube.com/watch?v=-1l5RXL9oag")).isFalse();
        assertThat(SourceSubforumRules.knownSite("https://evil-dcinside.com/board/extra/1")).isFalse();
        assertThat(SourceSubforumRules.knownSite("주소 아님")).isFalse();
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
