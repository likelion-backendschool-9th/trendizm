package com.trendizm.backend.lookup.domain.vo;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.lookup.domain.enums.SourceSite;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourcePostTest {

    private static SourcePost post(SourceSite site, String subforum, String postId) {
        return new SourcePost(site, subforum, postId);
    }

    @Test
    @DisplayName("디시 일반·마이너 글은 데스크톱·모바일·예전에 저장한 m. 없는 주소 모두 같은 값이고, 쿼리 순서·끝 /·다른 쿼리는 상관없다")
    void 디시() {
        SourcePost expected = post(SourceSite.DCINSIDE, "neologism", "189");
        assertThat(SourcePost.parse("https://gall.dcinside.com/board/view?id=neologism&no=189")).contains(expected);
        assertThat(SourcePost.parse("https://gall.dcinside.com/mgallery/board/view/?no=189&page=2&id=neologism")).contains(expected);
        assertThat(SourcePost.parse("https://m.dcinside.com/board/neologism/189")).contains(expected);
        assertThat(SourcePost.parse("  HTTPS://M.DCINSIDE.COM/board/neologism/189/  ")).contains(expected);
        assertThat(SourcePost.parse("https://dcinside.com/board/neologism/189")).contains(expected);

        assertThat(expected.desktopUrl()).isEqualTo("https://gall.dcinside.com/board/view/?id=neologism&no=189");
        assertThat(expected.mobileUrl()).isEqualTo("https://m.dcinside.com/board/neologism/189");
        assertThat(expected.boardUrl()).contains("https://gall.dcinside.com/board/lists/?id=neologism");
    }

    @Test
    @DisplayName("디시 미니 갤러리는 id를 따로 써서 일반·마이너와 다른 사이트 값이다")
    void 디시_미니() {
        SourcePost expected = post(SourceSite.DCINSIDE_MINI, "mz", "4");
        assertThat(SourcePost.parse("https://gall.dcinside.com/mini/board/view/?id=mz&no=4")).contains(expected);
        assertThat(SourcePost.parse("https://m.dcinside.com/mini/mz/4")).contains(expected);
        assertThat(SourcePost.parse("https://m.dcinside.com/board/mz/4")).isNotEqualTo(SourcePost.parse("https://m.dcinside.com/mini/mz/4"));

        assertThat(expected.desktopUrl()).isEqualTo("https://gall.dcinside.com/mini/board/view/?id=mz&no=4");
        assertThat(expected.mobileUrl()).isEqualTo("https://m.dcinside.com/mini/mz/4");
        assertThat(expected.boardUrl()).contains("https://gall.dcinside.com/mini/board/lists/?id=mz");
    }

    @Test
    @DisplayName("더쿠·에펨은 게시판 주소와 짧은 주소(글 id만)를 받고, 짧은 주소는 게시판을 모른다")
    void 더쿠_에펨() {
        assertThat(SourcePost.parse("https://theqoo.net/square/1246892330")).contains(post(SourceSite.THEQOO, "square", "1246892330"));
        assertThat(SourcePost.parse("https://theqoo.net/1246892330")).contains(post(SourceSite.THEQOO, null, "1246892330"));
        assertThat(SourcePost.parse("https://www.fmkorea.com/best/10707897812")).contains(post(SourceSite.FMKOREA, "best", "10707897812"));
        assertThat(SourcePost.parse("https://m.fmkorea.com/10707897812")).contains(post(SourceSite.FMKOREA, null, "10707897812"));

        assertThat(post(SourceSite.FMKOREA, null, "10707897812").desktopUrl()).isEqualTo("https://www.fmkorea.com/10707897812");
        assertThat(post(SourceSite.FMKOREA, null, "10707897812").boardUrl()).isEmpty();
        assertThat(post(SourceSite.THEQOO, "square", "1").desktopUrl()).isEqualTo("https://theqoo.net/square/1");
        assertThat(post(SourceSite.THEQOO, "square", "1").boardUrl()).contains("https://theqoo.net/square");
    }

    @Test
    @DisplayName("인스티즈는 m. 주소가 404라 모바일 주소도 www로 만들고, 루리웹은 분류 조각을 저장하지 않는다")
    void 인스티즈_루리웹() {
        SourcePost instiz = post(SourceSite.INSTIZ, "pt", "7941960");
        assertThat(SourcePost.parse("https://instiz.net/pt/7941960")).contains(instiz);
        assertThat(SourcePost.parse("https://m.instiz.net/pt/7941960")).contains(instiz);
        assertThat(instiz.mobileUrl()).isEqualTo(instiz.desktopUrl()).isEqualTo("https://www.instiz.net/pt/7941960");

        SourcePost ruliweb = post(SourceSite.RULIWEB, "300143", "77926402");
        assertThat(SourcePost.parse("https://bbs.ruliweb.com/community/board/300143/read/77926402")).contains(ruliweb);
        assertThat(SourcePost.parse("https://m.ruliweb.com/best/board/300143/read/77926402")).contains(ruliweb);
        assertThat(ruliweb.desktopUrl()).isEqualTo("https://bbs.ruliweb.com/community/board/300143/read/77926402");
        assertThat(ruliweb.mobileUrl()).isEqualTo("https://m.ruliweb.com/community/board/300143/read/77926402");
        assertThat(ruliweb.boardUrl()).contains("https://bbs.ruliweb.com/community/board/300143");
    }

    @Test
    @DisplayName("규칙이 없는 사이트·목록 주소·허용하지 않는 글자·너무 긴 id·주소가 아닌 값은 나누지 않는다")
    void 나누지_않음() {
        assertThat(SourcePost.parse("https://youtube.com/watch?v=-1l5RXL9oag")).isEmpty();
        assertThat(SourcePost.parse("https://evil-dcinside.com/board/extra/1")).isEmpty();
        assertThat(SourcePost.parse("https://gall.dcinside.com/board/lists/?id=extra")).isEmpty();
        assertThat(SourcePost.parse("https://m.dcinside.com/board/extra")).isEmpty();
        assertThat(SourcePost.parse("https://gall.dcinside.com/board/view?id=dc best&no=1")).isEmpty();
        assertThat(SourcePost.parse("https://gall.dcinside.com/board/view?id=dc%2Fbest&no=1")).isEmpty();
        assertThat(SourcePost.parse("https://gall.dcinside.com/board/view?id=extra&no=1a")).isEmpty();
        assertThat(SourcePost.parse("https://gall.dcinside.com/board/view?id=" + "a".repeat(101) + "&no=1")).isEmpty();
        assertThat(SourcePost.parse("https://fmkorea.com/123/456")).isEmpty();
        assertThat(SourcePost.parse("https://theqoo.net/square//1")).isEmpty();
        assertThat(SourcePost.parse("ftp://m.dcinside.com/board/extra/1")).isEmpty();
        assertThat(SourcePost.parse("m.dcinside.com/board/extra/1")).isEmpty();
        assertThat(SourcePost.parse("주소 아님")).isEmpty();
        assertThat(SourcePost.parse(null)).isEmpty();
    }
}
