package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse;
import com.trendizm.backend.lookup.application.dto.command.MemeListQuery;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.MemeSort;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class MemeServiceTest {

    @Autowired
    private MemeService memeService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private MemeCommentRepository commentRepository;

    @Autowired
    private MemeCommentService commentService;

    @Autowired
    private MemberRepository memberRepository;

    private Meme tmiVideo;
    private Meme tmiPost;
    private Meme hidden;

    /**
     * 저장 순서대로 TMI(영상), 알잘딱깔센, 중꺾마, 알빠노, TMI(게시물) 공개 문서 5개와 숨김 문서 TMI(숨김 출처) 1개.
     * TMI는 출처가 달라 문서가 셋이다. 테스트가 끝나면 롤백된다
     */
    @BeforeEach
    void setUp() {
        tmiVideo = memeRepository.save(Meme.create("TMI", 1L, "https://youtu.be/tmi01", "영상 제목"));
        memeRepository.save(Meme.create("알잘딱깔센", 1L, "https://example.com/1", null));
        memeRepository.save(Meme.create("중꺾마", 1L, "https://example.com/2", null));
        memeRepository.save(Meme.create("알빠노", 2L, "https://example.com/3", null));
        tmiPost = memeRepository.save(Meme.create("tmi", 2L, "https://x.com/someone/status/1", null));
        hidden = Meme.create("TMI", 2L, "https://example.com/hidden", null);
        hidden.hide();
        memeRepository.save(hidden);
    }

    @Test
    @DisplayName("단어로 찾으면 출처별 공개 문서 목록을 준다. 의견 수가 같으면 최근 등록순 (대소문자·앞뒤 공백 무시, 숨김 제외)")
    void 단어로_목록() {
        PageResponse<LookupMemesResponse.Search> page = memeService.getMemesByWord(" Tmi ", null, null, 0, 20);

        assertThat(page.content()).extracting(LookupMemesResponse.Search::id).containsExactly(tmiPost.getId(), tmiVideo.getId());
        assertThat(page.content()).extracting(LookupMemesResponse.Search::sourceUrl)
                .containsExactly("https://x.com/i/status/1", "https://youtube.com/watch?v=tmi01");
    }

    @Test
    @DisplayName("단어로 찾으면 공개 의견이 많은 문서가 먼저다 (숨긴 의견은 세지 않는다)")
    void 단어로_목록_의견_많은_순() {
        interpretationRepository.save(MemeInterpretation.create(tmiVideo.getId(), 1L, "뜻", "내용"));
        for (int i = 0; i < 2; i++) {
            MemeInterpretation hiddenOpinion = MemeInterpretation.create(tmiPost.getId(), 1L, "숨긴 뜻", "내용");
            hiddenOpinion.hide();
            interpretationRepository.save(hiddenOpinion);
        }

        assertThat(memeService.getMemesByWord("TMI", null, null, 0, 20).content()).extracting(LookupMemesResponse.Search::id)
                .containsExactly(tmiVideo.getId(), tmiPost.getId());
        // 나눠 받아도 순서와 전체 개수가 같다
        PageResponse<LookupMemesResponse.Search> second = memeService.getMemesByWord("TMI", null, null, 1, 1);
        assertThat(second.content()).extracting(LookupMemesResponse.Search::id).containsExactly(tmiPost.getId());
        assertThat(second.totalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("띄어쓰기가 다르거나 없는 단어면 빈 목록")
    void 단어로_목록_없음() {
        assertThat(memeService.getMemesByWord("알잘딱 깔센", null, null, 0, 20).content()).isEmpty();
        assertThat(memeService.getMemesByWord("없는단어", null, null, 0, 20).content()).isEmpty();
    }

    @Test
    @DisplayName("출처 주소를 함께 주면 그 출처의 문서만 준다 (모바일 링크로 찾아도 같은 문서)")
    void 단어와_출처로_찾기() {
        PageResponse<LookupMemesResponse.Search> page = memeService.getMemesByWord("TMI", "https://m.youtube.com/watch?v=tmi01&t=3s", null, 0, 20);

        assertThat(page.content()).extracting(LookupMemesResponse.Search::id).containsExactly(tmiVideo.getId());
        assertThat(page.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("출처가 다르거나 숨김 문서면 빈 목록이고, 빈 출처 주소는 출처로 거르지 않는다")
    void 단어와_출처로_찾기_없음() {
        assertThat(memeService.getMemesByWord("TMI", "https://example.com/other", null, 0, 20).content()).isEmpty();
        assertThat(memeService.getMemesByWord("TMI", "https://example.com/hidden", null, 0, 20).content()).isEmpty();
        assertThat(memeService.getMemesByWord("TMI", " ", null, 0, 20).totalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("문서 id로 하나를 조회한다")
    void 문서_조회() {
        LookupMemeResponse meme = memeService.getMeme(tmiVideo.getId(), null);

        assertThat(meme.word()).isEqualTo("tmi");
        assertThat(meme.title()).isEqualTo("영상 제목");
        assertThat(meme.createdAt()).isNotNull();
    }

    @Test
    @DisplayName("없거나 숨김인 문서는 MEME_NOT_FOUND")
    void 없는_문서() {
        for (Long id : new Long[] {-1L, hidden.getId()}) {
            assertThatThrownBy(() -> memeService.getMeme(id, null))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        }
    }

    private static MemeListQuery list(String keyword, MemeSite site, MemeSort sort) {
        return new MemeListQuery(keyword, site, sort, 0, 20);
    }

    private List<String> sourceUrls(MemeSite site) {
        return memeService.getMemes(list(null, site, MemeSort.LATEST)).content().stream()
                .map(LookupMemesResponse::sourceUrl).toList();
    }

    private MemeInterpretation opinion(Meme meme, Long userId, String meaning, int agree) {
        MemeInterpretation saved = interpretationRepository.save(
                MemeInterpretation.create(meme.getId(), userId, meaning, "내용"));
        interpretationRepository.addVoteCounts(saved.getId(), agree, 0);
        return interpretationRepository.findById(saved.getId()).orElseThrow();
    }

    /** 목록에는 공개 의견이 있는 문서만 나오므로 모든 문서(숨김 포함)에 의견을 하나씩 단다 */
    private void addOpinionToAll() {
        memeRepository.findByStatusInAndDeletedAtIsNull(List.of(MemeStatus.values()), Pageable.unpaged())
                .forEach(meme -> opinion(meme, 1L, "뜻", 0));
    }

    @Test
    @DisplayName("목록은 공개 문서만 최근 등록순으로 보여 준다 (같은 단어도 출처별로 나온다)")
    void 최근_목록() {
        addOpinionToAll();

        PageResponse<LookupMemesResponse> page = memeService.getMemes(list(null, MemeSite.ALL, MemeSort.LATEST));

        assertThat(page.content()).extracting(LookupMemesResponse::word)
                .containsExactly("tmi", "알빠노", "중꺾마", "알잘딱깔센", "tmi");
        assertThat(page.totalElements()).isEqualTo(5);
    }

    @Test
    @DisplayName("공개 의견이 없는 문서(의견이 모두 숨겨진 문서)는 목록과 전체 개수에서 빠진다")
    void 목록_의견_없는_문서() {
        opinion(tmiVideo, 1L, "뜻", 0);
        opinion(tmiPost, 1L, "숨긴 뜻", 0).hide();

        PageResponse<LookupMemesResponse> page = memeService.getMemes(list(null, MemeSite.ALL, MemeSort.LATEST));

        assertThat(page.content()).extracting(LookupMemesResponse::id).containsExactly(tmiVideo.getId());
        assertThat(page.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("목록에 공개 의견 수, 동의가 가장 많은 의견(같으면 최신), 그 의견의 댓글 수를 담는다")
    void 목록_대표_의견() {
        Long writer = memberRepository.save(Member.create("list@test.com", "pw", "밈장인", false)).getId();
        opinion(tmiVideo, writer, "먼저 쓴 3표", 3);
        MemeInterpretation top = opinion(tmiVideo, writer, "나중 쓴 3표", 3);
        opinion(tmiVideo, writer, "숨긴 9표", 9).hide();
        opinion(tmiPost, 999_999L, "탈퇴 회원", 0);
        MemeComment comment = commentRepository.save(MemeComment.create(top.getId(), null, writer, "댓글"));
        commentRepository.save(MemeComment.create(top.getId(), comment.getId(), writer, "대댓글"));
        commentRepository.save(MemeComment.create(top.getId(), null, writer, "지운 댓글")).markDeleted();

        List<LookupMemesResponse> memes = memeService.getMemes(list("tmi", MemeSite.ALL, MemeSort.OPINIONS)).content();

        assertThat(memes).extracting(LookupMemesResponse::id).containsExactly(tmiVideo.getId(), tmiPost.getId());
        assertThat(memes).extracting(LookupMemesResponse::opinionCount).containsExactly(2L, 1L);
        assertThat(memes.get(0).topOpinion().id()).isEqualTo(top.getId());
        assertThat(memes.get(0).topOpinion().agreeCount()).isEqualTo(3);
        assertThat(memes.get(0).topOpinion().authorNickname()).isEqualTo("밈장인");
        assertThat(memes.get(0).topOpinion().commentCount())
                .isEqualTo(commentService.getComments(top.getId(), null, 0, 10).totalElements())
                .isEqualTo(1);
        assertThat(memes.get(1).topOpinion().authorNickname()).isEqualTo("탈퇴한 회원");
        assertThat(memes.get(1).topOpinion().commentCount()).isZero();
    }

    @Test
    @DisplayName("대표 의견에 본문과 예문을 담고, 예문이 없으면 빈 배열이다")
    void 목록_대표_의견_본문_예문() {
        interpretationRepository.save(MemeInterpretation.create(
                tmiVideo.getId(), 1L, "너무 많은 정보", "굳이 몰라도 되는 정보를 말한다", List.of("그건 TMI야", "TMI 하나 풀게")));
        opinion(tmiPost, 1L, "예문 없는 뜻", 0);

        List<LookupMemesResponse> memes = memeService.getMemes(list("tmi", MemeSite.ALL, MemeSort.LATEST)).content();

        LookupMemesResponse.TopOpinion withExamples = memes.stream()
                .filter(meme -> meme.id().equals(tmiVideo.getId())).findFirst().orElseThrow().topOpinion();
        assertThat(withExamples.content()).isEqualTo("굳이 몰라도 되는 정보를 말한다");
        assertThat(withExamples.examples()).containsExactly("그건 TMI야", "TMI 하나 풀게");
        LookupMemesResponse.TopOpinion withoutExamples = memes.stream()
                .filter(meme -> meme.id().equals(tmiPost.getId())).findFirst().orElseThrow().topOpinion();
        assertThat(withoutExamples.examples()).isEmpty();
    }

    @Test
    @DisplayName("사이트로 거른다(하위 주소 포함). 다른 사이트 주소 안에 이름만 들어간 것은 그 사이트로 보지 않고, 나머지는 기타다")
    void 목록_사이트() {
        for (String url : List.of("https://vm.tiktok.com/ZS1", "https://www.instagram.com/p/abc/",
                "https://www.threads.net/@a/post/b", "https://blog.com/?u=https://x.com/a", "https://notx.com/1",
                "https://www.youtube.com/?app=desktop", "https://lite.tiktok.com/t/1", "https://nottiktok.com/1")) {
            memeRepository.save(Meme.create("사이트", 1L, url, null));
        }
        addOpinionToAll();

        assertThat(sourceUrls(MemeSite.YOUTUBE)).containsExactly("https://youtube.com?app=desktop", "https://youtube.com/watch?v=tmi01");
        assertThat(sourceUrls(MemeSite.X)).containsExactly("https://x.com/i/status/1");
        assertThat(sourceUrls(MemeSite.TIKTOK)).containsExactly("https://lite.tiktok.com/t/1", "https://vm.tiktok.com/ZS1");
        assertThat(sourceUrls(MemeSite.INSTAGRAM)).containsExactly("https://instagram.com/p/abc");
        assertThat(sourceUrls(MemeSite.THREADS)).containsExactly("https://threads.com/@a/post/b");
        assertThat(sourceUrls(MemeSite.OTHER)).hasSize(6)
                .allMatch(url -> url.contains("example.com") || url.contains("blog.com")
                        || url.contains("notx.com") || url.contains("nottiktok.com"));
        assertThat(sourceUrls(MemeSite.ALL)).hasSize(13);
    }

    @Test
    @DisplayName("커뮤니티 글 출처(주소를 저장하지 않음)는 플랫폼 사이트 필터에 들지 않고 기타에 든다")
    void 목록_사이트_커뮤니티_글() {
        memeRepository.save(Meme.create("커뮤", 1L, "https://m.dcinside.com/board/neologism/189", null));
        addOpinionToAll();

        assertThat(sourceUrls(MemeSite.YOUTUBE)).doesNotContain("https://gall.dcinside.com/board/view/?id=neologism&no=189");
        assertThat(sourceUrls(MemeSite.OTHER)).contains("https://gall.dcinside.com/board/view/?id=neologism&no=189");
    }

    @Test
    @DisplayName("링크로 찾기: 글 id가 사이트 전체에서 하나인 커뮤니티는 게시판 주소와 짧은 주소가 같은 문서다")
    void 링크로_찾기_짧은_주소() {
        Meme fm = memeRepository.save(Meme.create("득근", 1L, "https://www.fmkorea.com/best/10707897812", null));

        assertThat(memeService.getMemesByWord("득근", "https://m.fmkorea.com/10707897812", null, 0, 20).content())
                .extracting(LookupMemesResponse.Search::id).containsExactly(fm.getId());
        assertThat(memeService.getMemesByWord("득근", "https://www.fmkorea.com/humor/10707897812", null, 0, 20).content())
                .extracting(LookupMemesResponse.Search::id).containsExactly(fm.getId());
        assertThat(memeService.getMemesByWord("득근", "https://www.fmkorea.com/10707897813", null, 0, 20).content()).isEmpty();
    }

    @Test
    @DisplayName("주소로 해석되지 않아 원문 그대로 저장된 출처(http://, 대문자, www.)도 제 사이트로 거른다")
    void 목록_사이트_원문_주소() {
        for (String url : List.of("http://x.com/a|b", "https://x.com/c|d", "HTTP://WWW.X.com/e|f", "http://youtube.com/watch?v=a|b")) {
            memeRepository.save(Meme.create("원문", 1L, url, null));
        }
        addOpinionToAll();

        assertThat(sourceUrls(MemeSite.X))
                .containsExactly("HTTP://WWW.X.com/e|f", "https://x.com/c|d", "http://x.com/a|b", "https://x.com/i/status/1");
        assertThat(sourceUrls(MemeSite.YOUTUBE))
                .containsExactly("http://youtube.com/watch?v=a|b", "https://youtube.com/watch?v=tmi01");
    }

    @Test
    @DisplayName("keyword를 주면 단어에 keyword가 들어간 공개 문서만 (대소문자 무시, %·_는 글자 그대로)")
    void 검색() {
        memeRepository.save(Meme.create("100%", 1L, "https://example.com/percent", null));
        addOpinionToAll();

        assertThat(memeService.getMemes(list(" 알 ", MemeSite.ALL, MemeSort.LATEST)).content())
                .extracting(LookupMemesResponse::word).containsExactly("알빠노", "알잘딱깔센");
        assertThat(memeService.getMemes(list("TM", MemeSite.ALL, MemeSort.LATEST)).content())
                .extracting(LookupMemesResponse::id).containsExactly(tmiPost.getId(), tmiVideo.getId());
        assertThat(memeService.getMemes(list("%", MemeSite.ALL, MemeSort.LATEST)).content())
                .extracting(LookupMemesResponse::word).containsExactly("100%");
    }

    @Test
    @DisplayName("페이지 크기만큼 나눠서 보여 준다")
    void 페이지() {
        addOpinionToAll();

        for (MemeSort sort : MemeSort.values()) {
            PageResponse<LookupMemesResponse> page =
                    memeService.getMemes(new MemeListQuery("", MemeSite.ALL, sort, 1, 3));

            assertThat(page.content()).extracting(LookupMemesResponse::word).containsExactly("알잘딱깔센", "tmi");
            assertThat(page.page()).isEqualTo(1);
            assertThat(page.hasNext()).isFalse();
        }
    }

    @Test
    @DisplayName("인기 검색어용: 공개 문서가 있는 단어만 준다. 숨긴 문서만 있는 단어, 경고 단어, 지운 문서만 있는 단어는 뺀다")
    void 공개_문서가_있는_단어() {
        Meme warned = Meme.create("경고말", 1L, "https://example.com/warned", null);
        warned.warn();
        memeRepository.save(warned);
        Meme onlyHidden = Meme.create("숨긴말", 1L, "https://example.com/only-hidden", null);
        onlyHidden.hide();
        memeRepository.save(onlyHidden);
        Meme deleted = Meme.create("지운말", 1L, "https://example.com/deleted", null);
        deleted.markDeleted(LocalDateTime.now());
        memeRepository.save(deleted);

        assertThat(memeService.findWordsWithPublicMemes(List.of("tmi", "중꺾마", "경고말", "숨긴말", "지운말", "없는말")))
                .containsExactlyInAnyOrder("tmi", "중꺾마");
    }
}
