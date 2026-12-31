package com.trendizm.backend.lookup.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.SourceSite;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import java.text.Normalizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemeTest {

    private static final String SOURCE = "https://youtu.be/abc123";

    @Test
    @DisplayName("새 문서는 공개 상태이고 단어 앞뒤 공백을 지우고, 출처 주소는 정규화해 저장한다")
    void 문서_생성() {
        Meme meme = Meme.create("  알잘딱깔센 ", 1L, SOURCE, "영상 제목");

        assertThat(meme.getWord()).isEqualTo("알잘딱깔센");
        assertThat(meme.getSourceUrl()).isEqualTo("https://youtube.com/watch?v=abc123");
        assertThat(meme.getStatus()).isEqualTo(MemeStatus.PUBLIC);
        assertThat(meme.getUserId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("출처 주소는 필수다")
    void 출처_필수() {
        assertThatThrownBy(() -> Meme.create("TMI", 1L, null, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("단어는 소문자로 저장하고 띄어쓰기는 그대로 둔다")
    void 단어_정규화() {
        Meme meme = Meme.create(" TMI ", 1L, SOURCE, null);

        assertThat(meme.getWord()).isEqualTo("tmi");
        assertThat(Meme.normalizeWord(" 알잘딱 깔센 ")).isEqualTo("알잘딱 깔센");
    }

    @Test
    @DisplayName("눈으로 같아 보이는 단어는 같은 단어로 맞춘다 (보이지 않는 문자, 자모 분리형 한글, 전각 문자)")
    void 보이지_않는_차이_정규화() {
        assertThat(Meme.normalizeWord("TMI\u200B")).isEqualTo("tmi");
        assertThat(Meme.normalizeWord("\uFEFFTM\nI")).isEqualTo("tmi");
        assertThat(Meme.normalizeWord("ㅤTMIㅤ")).isEqualTo("tmi");
        assertThat(Meme.normalizeWord(Normalizer.normalize("알잘딱깔센", Normalizer.Form.NFD))).isEqualTo("알잘딱깔센");
        assertThat(Meme.normalizeWord("ＴＭＩ")).isEqualTo("tmi");
        assertThat(Meme.normalizeWord("\u200B\u3164")).isEmpty();
    }

    @Test
    @DisplayName("숨김을 풀면 단어에 경고가 걸려 있을 때는 경고 상태로, 아니면 공개로 돌아간다")
    void 숨김_해제() {
        Meme meme = Meme.create("중꺾마", 1L, SOURCE, null);

        meme.hide();
        assertThat(meme.isHidden()).isTrue();

        meme.show(false);
        assertThat(meme.getStatus()).isEqualTo(MemeStatus.PUBLIC);

        meme.hide();
        meme.show(true);
        assertThat(meme.getStatus()).isEqualTo(MemeStatus.WARNED);
        assertThat(meme.isWarned()).isTrue();
    }

    @Test
    @DisplayName("숨김이 아닌 문서는 show를 불러도 상태가 바뀌지 않는다")
    void 숨김_아닌_문서_해제() {
        Meme meme = Meme.create("중꺾마", 1L, SOURCE, null);

        meme.show(true);
        assertThat(meme.getStatus()).isEqualTo(MemeStatus.PUBLIC);
    }

    @Test
    @DisplayName("경고는 공개 문서만 경고 상태로 바꾸고, 해제는 경고 문서만 공개로 돌린다. 숨긴 문서는 둘 다 그대로다")
    void 경고_걸기_풀기() {
        Meme meme = Meme.create("중꺾마", 1L, SOURCE, null);
        meme.warn();
        assertThat(meme.getStatus()).isEqualTo(MemeStatus.WARNED);
        meme.unwarn();
        assertThat(meme.getStatus()).isEqualTo(MemeStatus.PUBLIC);

        Meme hidden = Meme.create("중꺾마", 1L, SOURCE, null);
        hidden.hide();
        hidden.warn();
        assertThat(hidden.getStatus()).isEqualTo(MemeStatus.HIDDEN);
        hidden.unwarn();
        assertThat(hidden.getStatus()).isEqualTo(MemeStatus.HIDDEN);
    }

    @Test
    @DisplayName("문서를 만들 때 썸네일은 비어 있고, 저장한 이미지 파일명을 나중에 기록한다")
    void 썸네일() {
        Meme meme = Meme.create("TMI", 1L, SOURCE, null);
        assertThat(meme.getThumbnail()).isNull();

        meme.changeThumbnail("0123456789abcdef0123456789abcdef.jpg");
        assertThat(meme.getThumbnail()).isEqualTo("0123456789abcdef0123456789abcdef.jpg");
    }

    @Test
    @DisplayName("커뮤니티 글 출처는 주소 대신 사이트·게시판·글 id로 저장하고, PC·모바일 주소는 그 값으로 만든다")
    void 커뮤니티_글_출처() {
        Meme fromDesktop = Meme.create("TMI", 1L, "https://gall.dcinside.com/mgallery/board/view/?id=neologism&no=189&page=2", null);
        Meme fromMobile = Meme.create("TMI", 1L, "https://m.dcinside.com/board/neologism/189", null);

        for (Meme meme : new Meme[] {fromDesktop, fromMobile}) {
            assertThat(meme.getSourceSite()).isEqualTo(SourceSite.DCINSIDE);
            assertThat(meme.getSourceSubforum()).isEqualTo("neologism");
            assertThat(meme.getSourcePostId()).isEqualTo("189");
            assertThat(meme.getSourcePost()).contains(new SourcePost(SourceSite.DCINSIDE, "neologism", "189"));
            assertThat(meme.getSourceUrl()).isEqualTo("https://gall.dcinside.com/board/view/?id=neologism&no=189");
            assertThat(meme.getSourceMobileUrl()).isEqualTo("https://m.dcinside.com/board/neologism/189");
        }
    }

    @Test
    @DisplayName("커뮤니티 글이 아닌 출처는 정규화한 주소만 저장하고, PC·모바일 주소가 같다")
    void 주소_출처() {
        Meme meme = Meme.create("TMI", 1L, SOURCE, null);

        assertThat(meme.getSourceSite()).isNull();
        assertThat(meme.getSourcePost()).isEmpty();
        assertThat(meme.getSourceMobileUrl()).isEqualTo(meme.getSourceUrl()).isEqualTo("https://youtube.com/watch?v=abc123");
    }

    @Test
    @DisplayName("게시판 이름은 앞뒤 공백을 지워 저장하고, 게시판 목록 주소는 이름이 있을 때 출처 글로 만든다")
    void 게시판_저장() {
        Meme meme = Meme.create("TMI", 1L, "https://gall.dcinside.com/board/view/?id=dcbest&no=1", null);
        assertThat(meme.getSourceSubforumName()).isNull();
        assertThat(meme.getSourceSubforumUrl()).isNull();

        meme.changeSourceSubforum("  실시간 베스트 갤러리  ");
        assertThat(meme.getSourceSubforumName()).isEqualTo("실시간 베스트 갤러리");
        assertThat(meme.getSourceSubforumUrl()).isEqualTo("https://gall.dcinside.com/board/lists/?id=dcbest");
    }

    @Test
    @DisplayName("게시판 이름이 100자를 넘거나 보이는 글자가 없거나 제어 문자가 있으면 저장하지 않고, 게시판을 모르는 출처도 저장하지 않는다")
    void 게시판_저장_안_함() {
        Meme meme = Meme.create("TMI", 1L, "https://gall.dcinside.com/board/view/?id=dcbest&no=1", null);
        meme.changeSourceSubforum("가".repeat(101));
        meme.changeSourceSubforum("   ");
        meme.changeSourceSubforum("\u00A0\u00A0");
        meme.changeSourceSubforum("실시간\u0000베스트");
        meme.changeSourceSubforum(null);
        assertThat(meme.getSourceSubforumName()).isNull();
        assertThat(meme.getSourceSubforumUrl()).isNull();

        Meme noBoard = Meme.create("TMI", 1L, "https://www.fmkorea.com/10707897812", null);
        noBoard.changeSourceSubforum("포텐 터짐");
        Meme notCommunity = Meme.create("TMI", 1L, SOURCE, null);
        notCommunity.changeSourceSubforum("포텐 터짐");
        assertThat(noBoard.getSourceSubforumName()).isNull();
        assertThat(notCommunity.getSourceSubforumName()).isNull();
    }
}
