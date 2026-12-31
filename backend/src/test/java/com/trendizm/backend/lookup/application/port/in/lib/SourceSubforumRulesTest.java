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
