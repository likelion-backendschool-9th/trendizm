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
    @DisplayName("클리앙·오늘의유머·웃긴대학·보배드림·인벤은 PC와 모바일 주소가 같은 글이고, 각자의 모바일 주소를 만든다")
    void PC_모바일_주소가_다른_커뮤니티() {
        SourcePost clien = post(SourceSite.CLIEN, "park", "19318257");
        assertThat(SourcePost.parse("https://www.clien.net/service/board/park/19318257?od=T31&po=0")).contains(clien);
        assertThat(SourcePost.parse("https://m.clien.net/service/board/park/19318257")).contains(clien);
        assertThat(clien.mobileUrl()).isEqualTo("https://m.clien.net/service/board/park/19318257");
        assertThat(clien.boardUrl()).contains("https://www.clien.net/service/board/park");

        SourcePost humor = post(SourceSite.TODAYHUMOR, "humorbest", "1800353");
        assertThat(SourcePost.parse("https://www.todayhumor.co.kr/board/view.php?table=humorbest&no=1800353&s_no=1800353"))
                .contains(humor);
        assertThat(SourcePost.parse("https://m.todayhumor.co.kr/view.php?table=humorbest&no=1800353")).contains(humor);
        assertThat(humor.desktopUrl()).isEqualTo("https://www.todayhumor.co.kr/board/view.php?table=humorbest&no=1800353");
        assertThat(humor.mobileUrl()).isEqualTo("https://m.todayhumor.co.kr/view.php?table=humorbest&no=1800353");

        SourcePost univ = post(SourceSite.HUMORUNIV, "pds", "1438206");
        assertThat(SourcePost.parse("https://web.humoruniv.com/board/humor/read.html?table=pds&st=day&page=0&number=1438206"))
                .contains(univ);
        assertThat(SourcePost.parse("https://m.humoruniv.com/board/read.html?table=pds&number=1438206")).contains(univ);
        assertThat(univ.mobileUrl()).isEqualTo("https://m.humoruniv.com/board/read.html?table=pds&number=1438206");

        SourcePost bobae = post(SourceSite.BOBAEDREAM, "freeb", "3463302");
        assertThat(SourcePost.parse("https://www.bobaedream.co.kr/view?code=freeb&No=3463302&bm=1")).contains(bobae);
        assertThat(SourcePost.parse("https://m.bobaedream.co.kr/board/bbs_view/freeb/3463302")).contains(bobae);
        assertThat(bobae.desktopUrl()).isEqualTo("https://www.bobaedream.co.kr/view?code=freeb&No=3463302");
        assertThat(bobae.boardUrl()).contains("https://www.bobaedream.co.kr/list?code=freeb");

        // 게임 이름 조각은 아무 값이어도 같은 글이라 저장하지 않는다
        SourcePost inven = post(SourceSite.INVEN, "4625", "4293865");
        assertThat(SourcePost.parse("https://www.inven.co.kr/board/lol/4625/4293865")).contains(inven);
        assertThat(SourcePost.parse("https://m.inven.co.kr/board/zzz/4625/4293865")).contains(inven);
        assertThat(SourcePost.parse("https://m.inven.co.kr/board/powerbbs.php?come_idx=4625&l=4293865")).contains(inven);
        assertThat(inven.desktopUrl()).isEqualTo("https://www.inven.co.kr/board/powerbbs.php?come_idx=4625&l=4293865");
        assertThat(inven.mobileUrl()).isEqualTo("https://m.inven.co.kr/board/powerbbs.php?come_idx=4625&l=4293865");
    }

    @Test
    @DisplayName("한 주소로 PC·모바일을 다 보여 주는 커뮤니티(MLB파크·NBA매니아·쿨엔조이·익스트림무비·개드립)는 모바일 주소가 PC 주소와 같다")
    void 주소가_하나인_커뮤니티() {
        SourcePost mlb = post(SourceSite.MLBPARK, "bullpen", "202611040119873343");
        assertThat(SourcePost.parse("https://mlbpark.donga.com/mp/b.php?p=1&b=bullpen&id=202611040119873343&select=&sig=abc"))
                .contains(mlb);
        assertThat(mlb.desktopUrl()).isEqualTo("https://mlbpark.donga.com/mp/b.php?m=view&b=bullpen&id=202611040119873343");
        assertThat(mlb.mobileUrl()).isEqualTo(mlb.desktopUrl());

        SourcePost mania = post(SourceSite.NBAMANIA, "nbatalk", "27314013");
        assertThat(SourcePost.parse("https://mania.kr/g2/bbs/board.php?bo_table=nbatalk&wr_id=27314013&page=2")).contains(mania);
        assertThat(mania.boardUrl()).contains("https://mania.kr/g2/bbs/board.php?bo_table=nbatalk");

        SourcePost cool = post(SourceSite.COOLENJOY, "jirum", "3583592");
        assertThat(SourcePost.parse("https://coolenjoy.net/bbs/jirum/3583592")).contains(cool);
        assertThat(SourcePost.parse("https://coolenjoy.net/bbs/board.php?bo_table=jirum&wr_id=3583592")).contains(cool);
        assertThat(cool.mobileUrl()).isEqualTo("https://coolenjoy.net/bbs/jirum/3583592");

        // 글 번호가 사이트 전체에서 하나라 짧은 주소도 같은 글이다
        assertThat(SourcePost.parse("https://extmovie.com/movietalk/94485166"))
                .contains(post(SourceSite.EXTMOVIE, "movietalk", "94485166"));
        assertThat(SourcePost.parse("https://extmovie.com/94485166")).contains(post(SourceSite.EXTMOVIE, null, "94485166"));
        assertThat(SourcePost.parse("https://www.dogdrip.net/dogdrip/46427713"))
                .contains(post(SourceSite.DOGDRIP, "dogdrip", "46427713"));
        assertThat(post(SourceSite.DOGDRIP, null, "46427713").desktopUrl()).isEqualTo("https://www.dogdrip.net/46427713");
    }

    @Test
    @DisplayName("네이트판·블라인드는 게시판이 없고, 블라인드는 제목 조각을 버리고 글 id만 저장한다")
    void 게시판이_없는_커뮤니티() {
        SourcePost pann = post(SourceSite.NATEPANN, null, "375804946");
        assertThat(SourcePost.parse("https://pann.nate.com/talk/375804946")).contains(pann);
        assertThat(SourcePost.parse("https://m.pann.nate.com/talk/375804946?page=1")).contains(pann);
        assertThat(pann.mobileUrl()).isEqualTo("https://m.pann.nate.com/talk/375804946");
        assertThat(pann.boardUrl()).isEmpty();
        // 글 페이지에서 읽은 카테고리를 채우면 게시판 주소가 생기고, 글 주소는 그대로다
        assertThat(post(SourceSite.NATEPANN, "c20028", "375804946").boardUrl()).contains("https://pann.nate.com/talk/c20028");
        assertThat(post(SourceSite.NATEPANN, "c20028", "375804946").desktopUrl()).isEqualTo("https://pann.nate.com/talk/375804946");

        SourcePost blind = post(SourceSite.BLIND, null, "yziwl7vi");
        assertThat(SourcePost.parse("https://www.teamblind.com/kr/post/%EA%B1%B4%EB%B3%B4-%EC%9D%B8%ED%84%B4-yziwl7vi"))
                .contains(blind);
        assertThat(SourcePost.parse("https://www.teamblind.com/kr/post/건보-인턴-yziwl7vi")).contains(blind);
        assertThat(SourcePost.parse("https://www.teamblind.com/kr/post/yziwl7vi")).contains(blind);
        assertThat(blind.desktopUrl()).isEqualTo("https://www.teamblind.com/kr/post/yziwl7vi");
        assertThat(blind.boardUrl()).isEmpty();
        assertThat(post(SourceSite.BLIND, "부동산", "yziwl7vi").boardUrl())
                .contains("https://www.teamblind.com/kr/topics/%EB%B6%80%EB%8F%99%EC%82%B0");
    }

    @Test
    @DisplayName("뽐뿌는 PC·모바일 주소가 다르고, 목록 쪽 번호(page, divpage)와 extref는 버린다")
    void 뽐뿌() {
        SourcePost ppomppu = post(SourceSite.PPOMPPU, "freeboard", "10247420");
        assertThat(SourcePost.parse("https://www.ppomppu.co.kr/zboard/view.php?id=freeboard&page=1&divpage=1915&no=10247420"))
                .contains(ppomppu);
        assertThat(SourcePost.parse(
                "https://m.ppomppu.co.kr/new/bbs_view.php?id=freeboard&page=1&divpage=1915&no=10247420&extref=1"))
                .contains(ppomppu);
        assertThat(SourcePost.parse("https://www.ppomppu.co.kr/zboard/view.php?id=freeboard&no=10247420")).contains(ppomppu);
        assertThat(ppomppu.desktopUrl()).isEqualTo("https://www.ppomppu.co.kr/zboard/view.php?id=freeboard&no=10247420");
        assertThat(ppomppu.mobileUrl()).isEqualTo("https://m.ppomppu.co.kr/new/bbs_view.php?id=freeboard&no=10247420");
        assertThat(ppomppu.boardUrl()).contains("https://www.ppomppu.co.kr/zboard/zboard.php?id=freeboard");
        assertThat(SourcePost.parse("https://www.ppomppu.co.kr/zboard/zboard.php?id=freeboard")).isEmpty();
    }

    @Test
    @DisplayName("퀘이사존은 PC·모바일·공유 주소가 같다")
    void 퀘이사존() {
        SourcePost quasar = post(SourceSite.QUASARZONE, "qb_free", "8926964");
        assertThat(SourcePost.parse("https://quasarzone.com/bbs/qb_free/views/8926964")).contains(quasar);
        assertThat(quasar.desktopUrl()).isEqualTo("https://quasarzone.com/bbs/qb_free/views/8926964");
        assertThat(quasar.mobileUrl()).isEqualTo(quasar.desktopUrl());
        assertThat(quasar.boardUrl()).contains("https://quasarzone.com/bbs/qb_free");
        assertThat(SourcePost.parse("https://quasarzone.com/bbs/qb_free")).isEmpty();
    }

    @Test
    @DisplayName("무코는 글 번호가 사이트 전체에서 하나라 게시판 주소·모아 보기·짧은 주소가 같은 글이고, 모아 보기는 게시판으로 두지 않는다")
    void 무코() {
        assertThat(SourcePost.parse("https://muko.kr/event/21960432")).contains(post(SourceSite.MUKO, "event", "21960432"));
        assertThat(SourcePost.parse("https://muko.kr/all/21960432")).contains(post(SourceSite.MUKO, null, "21960432"));
        assertThat(SourcePost.parse("https://muko.kr/hot/21960432")).contains(post(SourceSite.MUKO, null, "21960432"));
        assertThat(SourcePost.parse("https://www.muko.kr/21960432")).contains(post(SourceSite.MUKO, null, "21960432"));
        assertThat(SourcePost.parse("https://muko.kr/index.php?mid=free&document_srl=21960432"))
                .contains(post(SourceSite.MUKO, "free", "21960432"));
        assertThat(SourcePost.parse("https://muko.kr/index.php?mid=all&document_srl=21960432"))
                .contains(post(SourceSite.MUKO, null, "21960432"));
        assertThat(post(SourceSite.MUKO, "event", "21960432").desktopUrl()).isEqualTo("https://muko.kr/event/21960432");
        assertThat(post(SourceSite.MUKO, null, "21960432").desktopUrl()).isEqualTo("https://muko.kr/21960432");
        assertThat(post(SourceSite.MUKO, "event", "21960432").boardUrl()).contains("https://muko.kr/event");
        assertThat(SourcePost.parse("https://muko.kr/all/category/2825533")).isEmpty();
        assertThat(SourcePost.parse("https://muko.kr/db/movie/19512006")).isEmpty();
        assertThat(SourcePost.parse("https://muko.kr/free")).isEmpty();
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
        assertThat(SourcePost.parse("https://www.clien.net/service/board/park")).isEmpty();
        assertThat(SourcePost.parse("https://mlbpark.donga.com/mp/b.php?m=list&b=bullpen&id=1")).isEmpty();
        assertThat(SourcePost.parse("https://coolenjoy.net/bbs/board/1")).isEmpty();
        assertThat(SourcePost.parse("https://www.teamblind.com/kr/post/")).isEmpty();
        assertThat(SourcePost.parse("https://www.teamblind.com/kr/topics/블라블라")).isEmpty();
        assertThat(SourcePost.parse("https://pann.nate.com/talk/ranking")).isEmpty();
        assertThat(SourcePost.parse("주소 아님")).isEmpty();
        assertThat(SourcePost.parse(null)).isEmpty();
    }
}
