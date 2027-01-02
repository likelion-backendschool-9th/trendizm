package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeSourceSubforumService;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.PageTitle;
import com.trendizm.backend.lookup.application.port.out.external.WebPageTitleClient;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 게시판 채우기. 외부 접속(WebPageTitleClient)은 mock으로 바꾼다.
 * 게시판은 문서 작성이 커밋된 뒤 다른 스레드·트랜잭션에서 채워서, 테스트 데이터도 커밋되어야 한다.
 * 그래서 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@TestPropertySource(properties = "trendizm.lookup.source-subforum.fetch-enabled=true")
@Sql(statements = {"DELETE FROM meme_interpretations", "DELETE FROM memes", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemeSourceSubforumServiceTest {

    private static final String SOURCE = "https://gall.dcinside.com/board/view?id=dcbest&no=118482";
    private static final String BOARD = "https://gall.dcinside.com/board/lists/?id=dcbest";
    /** SOURCE와 같은 글의 모바일 주소. 사이트·게시판·글 id가 같아서 같은 게시판 주소를 만든다 */
    private static final String MOBILE_SOURCE = "https://m.dcinside.com/board/dcbest/118482";
    private static final String TITLE = "실시간 베스트 갤러리 - 커뮤니티 포털 디시인사이드";

    @Autowired
    private MemeSourceSubforumService subforumService;

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemberService memberService;

    @MockitoBean
    private WebPageTitleClient webPageTitleClient;

    private Long saveMeme(String sourceUrl) {
        return memeRepository.save(Meme.create("TMI", 1L, sourceUrl, null)).getId();
    }

    private Meme meme(Long memeId) {
        return memeRepository.findById(memeId).orElseThrow();
    }

    @Test
    @DisplayName("규칙이 있는 출처는 게시판 페이지 제목으로 이름과 주소를 채운다")
    void 채움() {
        Long memeId = saveMeme(SOURCE);
        given(webPageTitleClient.fetchTitle(BOARD))
                .willReturn(Optional.of(new PageTitle(URI.create(BOARD), TITLE, "")));

        subforumService.fillSourceSubforum(memeId);

        Meme filled = meme(memeId);
        assertThat(filled.getSourceSubforumName()).isEqualTo("실시간 베스트 갤러리");
        assertThat(filled.getSourceSubforumUrl()).isEqualTo(BOARD);
    }

    @Test
    @DisplayName("모바일 글 주소로 만든 문서도 사이트·게시판 id로 같은 게시판 주소에 접속한다")
    void 모바일_주소() {
        Long memeId = saveMeme(MOBILE_SOURCE);
        given(webPageTitleClient.fetchTitle(BOARD))
                .willReturn(Optional.of(new PageTitle(URI.create(BOARD), TITLE, "")));

        subforumService.fillSourceSubforum(memeId);

        assertThat(meme(memeId).getSourceSubforumName()).isEqualTo("실시간 베스트 갤러리");
        assertThat(meme(memeId).getSourceSubforumUrl()).isEqualTo(BOARD);
    }

    @Test
    @DisplayName("주소에 게시판이 없는 네이트판은 글 페이지에서 카테고리 id와 이름을 채워 게시판 주소까지 만든다")
    void 글_페이지에서_채움() {
        String post = "https://pann.nate.com/talk/375800668";
        Long memeId = saveMeme("https://m.pann.nate.com/talk/375800668");
        given(webPageTitleClient.fetchTitle(post)).willReturn(Optional.of(new PageTitle(URI.create(post),
                "대체 1994년도에는 | 네이트 판", "<a href=\"/talk/c20028\"  >엔터톡</a>")));

        subforumService.fillSourceSubforum(memeId);

        Meme filled = meme(memeId);
        assertThat(filled.getSourceSubforumName()).isEqualTo("엔터톡");
        assertThat(filled.getSourceSubforumUrl()).isEqualTo("https://pann.nate.com/talk/c20028");
        // 게시판을 채워도 게시판 없는 주소로 같은 문서를 찾는다
        assertThat(memeRepository.findSamePost("tmi", SourcePost.parse(post).orElseThrow()))
                .map(Meme::getId).contains(memeId);
    }

    @Test
    @DisplayName("블라인드는 글 페이지 제목의 채널 이름으로 채우고, 채널 주소는 이름을 인코딩해 만든다")
    void 블라인드_채널() {
        String post = "https://www.teamblind.com/kr/post/wyjr1qqg";
        Long memeId = saveMeme("https://www.teamblind.com/kr/post/근데-진짜-영끌이-있음-wyjr1qqg");
        given(webPageTitleClient.fetchTitle(post)).willReturn(Optional.of(new PageTitle(URI.create(post),
                "블라인드 | 부동산: 근데 진짜 영끌이 있음??", "")));

        subforumService.fillSourceSubforum(memeId);

        assertThat(meme(memeId).getSourceSubforumName()).isEqualTo("부동산");
        assertThat(meme(memeId).getSourceSubforumUrl())
                .isEqualTo("https://www.teamblind.com/kr/topics/%EB%B6%80%EB%8F%99%EC%82%B0");
    }

    @Test
    @DisplayName("규칙이 없는 사이트와 게시판을 모르는 짧은 주소는 접속하지 않는다")
    void 게시판_모름() {
        Long youtube = saveMeme("https://www.youtube.com/watch?v=abc123");
        Long shortUrl = saveMeme("https://www.fmkorea.com/10707897812");

        subforumService.fillSourceSubforum(youtube);
        subforumService.fillSourceSubforum(shortUrl);

        verify(webPageTitleClient, never()).fetchTitle(any());
    }

    @Test
    @DisplayName("이미 채워져 있으면 게시판 페이지에 접속하지 않는다")
    void 이미_채워짐() {
        Meme filled = Meme.create("TMI", 1L, SOURCE, null);
        filled.changeSourceSubforum("실시간 베스트 갤러리");
        Long memeId = memeRepository.save(filled).getId();

        subforumService.fillSourceSubforum(memeId);

        verify(webPageTitleClient, never()).fetchTitle(any());
        assertThat(meme(memeId).getSourceSubforumName()).isEqualTo("실시간 베스트 갤러리");
    }

    @Test
    @DisplayName("지워진 문서는 접속하지 않고 저장하지 않는다")
    void 지워진_문서() {
        Meme deleted = Meme.create("TMI", 1L, SOURCE, null);
        deleted.markDeleted(LocalDateTime.now());
        Long memeId = memeRepository.save(deleted).getId();

        subforumService.fillSourceSubforum(memeId);

        verify(webPageTitleClient, never()).fetchTitle(any());
        assertThat(meme(memeId).getSourceSubforumName()).isNull();
    }

    @Test
    @DisplayName("게시판 페이지를 못 받으면 이름과 주소는 비워 둔다")
    void 접속_실패() {
        Long memeId = saveMeme(SOURCE);
        given(webPageTitleClient.fetchTitle(BOARD)).willReturn(Optional.empty());

        subforumService.fillSourceSubforum(memeId);

        assertThat(meme(memeId).getSourceSubforumName()).isNull();
        assertThat(meme(memeId).getSourceSubforumUrl()).isNull();
    }

    @Test
    @DisplayName("받는 사이 문서가 지워지면 저장하지 않는다")
    void 받는_사이_삭제() {
        Long memeId = saveMeme(SOURCE);
        given(webPageTitleClient.fetchTitle(BOARD)).willAnswer(invocation -> {
            Meme target = meme(memeId);
            target.markDeleted(LocalDateTime.now());
            memeRepository.save(target);
            return Optional.of(new PageTitle(URI.create(BOARD), TITLE, ""));
        });

        subforumService.fillSourceSubforum(memeId);

        Meme deleted = meme(memeId);
        assertThat(deleted.isDeleted()).isTrue();
        assertThat(deleted.getSourceSubforumName()).isNull();
        assertThat(deleted.getSourceSubforumUrl()).isNull();
    }

    @Test
    @DisplayName("의견 작성으로 문서가 새로 만들어지면, 커밋 뒤 게시판 전용 스레드에서 채운다")
    void 문서_생성_후_자동() throws Exception {
        Long writer = memberService.register(new RegisterMemberCommand("subforum@test.com", "encoded", "게시판러", false));
        AtomicReference<String> threadName = new AtomicReference<>();
        given(webPageTitleClient.fetchTitle(BOARD)).willAnswer(invocation -> {
            threadName.set(Thread.currentThread().getName());
            return Optional.of(new PageTitle(URI.create(BOARD), TITLE, ""));
        });

        Long memeId = interpretationService.createInterpretation(new CreateMemeInterpretationCommand(
                "TMI", writer, "뜻", "내용", SOURCE, null)).memeId();

        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (meme(memeId).getSourceSubforumName() == null && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
        }
        assertThat(meme(memeId).getSourceSubforumName()).isEqualTo("실시간 베스트 갤러리");
        assertThat(threadName.get()).startsWith("meme-subforum-");
    }
}
