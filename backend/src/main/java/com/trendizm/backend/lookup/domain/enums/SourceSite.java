package com.trendizm.backend.lookup.domain.enums;

/**
 * 출처 글을 (사이트, 게시판, 글 id)로 나눠 저장하는 사이트(memes.source_site). 주소를 나누고 만드는 규칙은 SourcePost에 있다.
 * label은 화면에 보이는 사이트 이름이다. 한 사이트를 둘로 나눈 값(디시 미니 갤러리)은 이름이 같다.
 * postIdPerSubforum은 글 id가 게시판마다 따로 매겨지는지다. false면 글 id만으로 같은 글인지 본다
 * (예: 에펨코리아는 게시판 없는 짧은 주소로도 같은 글이 열린다).
 */
public enum SourceSite {

    /** 일반·마이너 갤러리. 둘은 갤러리 id를 같이 쓰고, 일반 주소로 열면 디시가 마이너 주소로 옮겨 준다 */
    DCINSIDE("디시인사이드", true),
    /** 미니 갤러리. id를 일반·마이너와 따로 써서 같은 id의 다른 갤러리가 있을 수 있다 */
    DCINSIDE_MINI("디시인사이드", true),
    THEQOO("더쿠", false),
    INSTIZ("인스티즈", true),
    RULIWEB("루리웹", true),
    FMKOREA("에펨코리아", false),
    CLIEN("클리앙", true),
    /** 주소에는 글 번호만 있다. 게시판(톡톡 카테고리 id, 예: c20028)은 글 페이지에서 읽어 나중에 채운다 */
    NATEPANN("네이트판", false),
    TODAYHUMOR("오늘의유머", true),
    HUMORUNIV("웃긴대학", true),
    MLBPARK("MLB파크", true),
    NBAMANIA("NBA매니아", true),
    EXTMOVIE("익스트림무비", false),
    DOGDRIP("개드립", false),
    /** 게시판은 come_idx(숫자)로 둔다. 주소의 게임 이름 조각은 아무 값이어도 같은 글이 열린다 */
    INVEN("인벤", true),
    COOLENJOY("쿨엔조이", true),
    BOBAEDREAM("보배드림", true),
    /**
     * 주소에는 글 id만 있다. 주소의 제목 조각은 바뀌거나 없어도 같은 글이 열린다.
     * 게시판(채널 이름, 예: 부동산)은 글 페이지 제목에서 읽어 나중에 채운다
     */
    BLIND("블라인드", false),
    /** 글 번호(document_srl)가 사이트 전체에서 하나다. 게시판이 다른 주소(/all/N, /event/N)로도 같은 글이 열린다 */
    MUKO("무코", false),
    QUASARZONE("퀘이사존", true),
    PPOMPPU("뽐뿌", true);

    private final String label;
    private final boolean postIdPerSubforum;

    SourceSite(String label, boolean postIdPerSubforum) {
        this.label = label;
        this.postIdPerSubforum = postIdPerSubforum;
    }

    public String getLabel() {
        return label;
    }

    public boolean isPostIdPerSubforum() {
        return postIdPerSubforum;
    }
}
