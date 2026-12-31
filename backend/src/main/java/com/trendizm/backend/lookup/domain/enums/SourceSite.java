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
    FMKOREA("에펨코리아", false);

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
