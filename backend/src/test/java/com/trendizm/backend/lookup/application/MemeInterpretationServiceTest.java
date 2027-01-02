package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse;
import com.trendizm.backend.lookup.application.dto.command.AddMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.event.MemeCreatedEvent;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationResponse;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.dto.LookupMemeResponse;
import com.trendizm.backend.lookup.application.dto.command.VoteMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.event.MemeViewedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationSort;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeVoteType;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@RecordApplicationEvents
class MemeInterpretationServiceTest {

    @Autowired
    private MemeCommentService commentService;

    @Autowired
    private MemeAccuseService accuseService;

    @Autowired
    private ApplicationEvents events;

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeService memeService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    /** 없는 회원 id. 닉네임이 "탈퇴한 회원"으로 나온다 */
    private static final Long UNKNOWN_USER = -1L;

    private Long writer;
    private Long reader;
    private Meme tmi;
    private Meme hidden;

    /** 공개 문서 tmi와 숨김 문서 알숨김의 출처. 의견 작성 command도 TMI_SOURCE를 쓴다 */
    private static final String TMI_SOURCE = "https://youtu.be/tmi01";
    private static final String HIDDEN_SOURCE = "https://example.com/hidden";

    /** 회원 2명, 공개 문서 tmi(의견 없음), 숨김 문서 알숨김. 테스트가 끝나면 롤백된다 */
    @BeforeEach
    void setUp() {
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "밈장인", false));
        reader = memberService.register(new RegisterMemberCommand("reader@test.com", "encoded", "TMI러", false));
        tmi = memeRepository.save(Meme.create("TMI", 1L, TMI_SOURCE, null));
        hidden = Meme.create("알숨김", 1L, HIDDEN_SOURCE, null);
        hidden.hide();
        memeRepository.save(hidden);
    }

    private CreateMemeInterpretationCommand command(String word, String sourceUrl) {
        return new CreateMemeInterpretationCommand(word, writer, "뜻", "내용", sourceUrl, "영상 제목");
    }

    private CreateMemeInterpretationCommand command(String word) {
        return command(word, "https://video.example.com/watch/01");
    }

    @Test
    @DisplayName("문서가 없는 단어·출처로 첫 의견을 쓰면 문서가 함께 만들어지고, 출처는 문서에 저장된다")
    void 첫_의견으로_문서_생성() {
        LookupInterpretationsResponse created = interpretationService.createInterpretation(command(" 알잘딱깔센 "));

        LookupMemeResponse meme = memeService.getMeme(created.memeId(), null);
        assertThat(created.memeId()).isEqualTo(meme.id());
        assertThat(created.userId()).isEqualTo(writer);
        assertThat(created.authorNickname()).isEqualTo("밈장인");
        assertThat(created.agreeCount()).isZero();
        assertThat(created.disagreeCount()).isZero();
        assertThat(meme.sourceUrl()).isEqualTo("https://video.example.com/watch/01");
        assertThat(meme.title()).isEqualTo("영상 제목");
    }

    @Test
    @DisplayName("DB 제약이 없어 같은 단어·주소의 문서가 둘 생겨도(Redis 재시작 등) 찾기·쓰기 모두 먼저 만든 문서로 모인다")
    void 같은_주소_중복이면_먼저_만든_문서() {
        String url = "https://video.example.com/watch/dup";
        Meme first = memeRepository.save(Meme.create("중복말", 1L, url, null));
        memeRepository.save(Meme.create("중복말", 1L, url, null));

        assertThat(interpretationService.createInterpretation(command("중복말", url)).memeId()).isEqualTo(first.getId());
        assertThat(memeService.getMemesByWord("중복말", url, null, 0, 20).content())
                .extracting(LookupMemesResponse.Search::id).containsExactly(first.getId());
    }

    @Test
    @DisplayName("같은 단어·출처면 대소문자나 모바일·웹 링크가 달라도 있는 문서에 붙고, 제목은 바꾸지 않는다")
    void 같은_단어_출처면_기존_문서() {
        LookupInterpretationsResponse created =
                interpretationService.createInterpretation(command("Tmi", "https://m.youtube.com/watch?v=tmi01&t=3s"));

        assertThat(created.memeId()).isEqualTo(tmi.getId());
        assertThat(memeService.getMeme(tmi.getId(), null).title()).isNull();
        assertThat(memeService.getMemesByWord("tmi", null, null, 0, 20).totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("커뮤니티 글은 데스크톱·모바일 어느 주소로 쓰거나 찾아도 같은 문서이고, 응답에는 PC·모바일 주소를 함께 준다")
    void 디시_데스크톱_모바일_같은_문서() {
        LookupInterpretationsResponse created = interpretationService.createInterpretation(
                command("킹받네", "https://gall.dcinside.com/mgallery/board/view/?id=neologism&no=189&page=2"));
        LookupInterpretationsResponse again =
                interpretationService.createInterpretation(command("킹받네", "https://m.dcinside.com/board/neologism/189"));

        assertThat(again.memeId()).isEqualTo(created.memeId());
        assertThat(memeService.getMeme(created.memeId(), null).sourceUrl())
                .isEqualTo("https://gall.dcinside.com/board/view/?id=neologism&no=189");
        assertThat(memeService.getMeme(created.memeId(), null).sourceMobileUrl())
                .isEqualTo("https://m.dcinside.com/board/neologism/189");
        assertThat(memeService.getMemesByWord("킹받네", "https://m.dcinside.com/board/neologism/189/", null, 0, 20).content())
                .extracting(LookupMemesResponse.Search::id).containsExactly(created.memeId());
        assertThat(memeService.getMemesByWord("킹받네", "https://gall.dcinside.com/mgallery/board/view?id=neologism&no=189", null, 0, 20).content())
                .extracting(LookupMemesResponse.Search::id).containsExactly(created.memeId());
    }

    @Test
    @DisplayName("문서를 새로 만들 때만 썸네일 채우기 이벤트(MemeCreatedEvent)를 낸다. 있는 문서에 붙으면 내지 않는다")
    void 새_문서_이벤트() {
        LookupInterpretationsResponse created =
                interpretationService.createInterpretation(command("TMI", "https://x.com/someone/status/1"));
        interpretationService.createInterpretation(command("TMI", TMI_SOURCE));

        assertThat(events.stream(MemeCreatedEvent.class)).containsExactly(new MemeCreatedEvent(created.memeId()));
    }

    @Test
    @DisplayName("의견 추가, 동의·비동의, 투표 변경·취소가 실제로 일어나면 의견 변경 이벤트를 내고, 바뀐 게 없으면 내지 않는다")
    void 의견_변경_이벤트() {
        Long interpretationId = interpretationService.addInterpretation(
                new AddMemeInterpretationCommand(tmi.getId(), writer, "뜻", "내용")).id();
        MemeOpinionsChangedEvent changed = new MemeOpinionsChangedEvent(tmi.getId());
        assertThat(events.stream(MemeOpinionsChangedEvent.class)).containsExactly(changed);

        interpretationService.vote(new VoteMemeInterpretationCommand(interpretationId, reader, MemeVoteType.DISAGREE));
        interpretationService.vote(new VoteMemeInterpretationCommand(interpretationId, reader, MemeVoteType.DISAGREE));
        interpretationService.vote(new VoteMemeInterpretationCommand(interpretationId, reader, MemeVoteType.AGREE));
        interpretationService.cancelVote(interpretationId, reader);
        interpretationService.cancelVote(interpretationId, reader);

        // 추가 1 + 비동의 1 + (같은 비동의는 없음) + 동의로 변경 1 + 취소 1 + (이미 취소는 없음)
        assertThat(events.stream(MemeOpinionsChangedEvent.class)).hasSize(4).containsOnly(changed);
    }

    @Test
    @DisplayName("같은 단어라도 출처가 다르면 새 문서를 만든다")
    void 출처가_다르면_새_문서() {
        LookupInterpretationsResponse created =
                interpretationService.createInterpretation(command("TMI", "https://x.com/someone/status/1"));

        assertThat(created.memeId()).isNotEqualTo(tmi.getId());
        assertThat(memeService.getMemesByWord("tmi", null, null, 0, 20).content()).extracting(LookupMemesResponse.Search::id)
                .containsExactly(created.memeId(), tmi.getId());
    }

    @Test
    @DisplayName("고른 문서에 의견을 쓸 수 있고, 없거나 숨김인 문서면 MEME_NOT_FOUND")
    void 고른_문서에_작성() {
        LookupMemeInterpretationsResponse created = interpretationService.addInterpretation(
                new AddMemeInterpretationCommand(tmi.getId(), reader, "뜻", "내용"));

        assertThat(created.memeId()).isEqualTo(tmi.getId());
        assertThat(created.authorNickname()).isEqualTo("TMI러");
        for (Long memeId : new Long[] {-1L, hidden.getId()}) {
            assertThatThrownBy(() -> interpretationService.addInterpretation(
                    new AddMemeInterpretationCommand(memeId, reader, "뜻", "내용")))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("정규화한 출처 주소가 2000자를 넘으면 MEME_SOURCE_URL_TOO_LONG (http를 https로 바꾸면 한 글자 는다)")
    void 정규화로_길어지는_주소() {
        String url = "http://example.com/" + "a".repeat(Meme.MAX_SOURCE_URL_LENGTH - "http://example.com/".length());

        assertThatThrownBy(() -> interpretationService.createInterpretation(command("TMI", url)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_SOURCE_URL_TOO_LONG);
    }

    @Test
    @DisplayName("소문자로 바꾸면 100자를 넘는 단어는 MEME_WORD_TOO_LONG (\"İ\"는 소문자로 2글자)")
    void 소문자로_길어지는_단어() {
        assertThatThrownBy(() -> interpretationService.createInterpretation(command("İ".repeat(51))))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_WORD_TOO_LONG);

        LookupInterpretationsResponse created = interpretationService.createInterpretation(command("İ".repeat(50)));
        assertThat(created.memeId()).isNotNull();
    }

    @Test
    @DisplayName("보이지 않는 문자만 있는 단어는 MEME_WORD_BLANK, 보이지 않는 문자가 섞인 단어는 같은 문서에 붙는다")
    void 보이지_않는_문자_단어() {
        assertThatThrownBy(() -> interpretationService.createInterpretation(command("\u200Bㅤ", TMI_SOURCE)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_WORD_BLANK);

        LookupInterpretationsResponse created = interpretationService.createInterpretation(command("TMI\u200B", TMI_SOURCE));
        assertThat(created.memeId()).isEqualTo(tmi.getId());
    }

    @Test
    @DisplayName("숨김 문서의 단어·출처로 쓰면 새 문서를 만들지 않고 MEME_NOT_FOUND")
    void 숨김_문서에_작성() {
        assertThatThrownBy(() -> interpretationService.createInterpretation(command("알숨김", HIDDEN_SOURCE)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
    }

    @Test
    @DisplayName("목록은 찬성 - 반대가 큰 순서, 같으면 최신순")
    void 신뢰도순_목록() {
        MemeInterpretation low = saveWithVotes("반대 많음", 1, 3);   // -2
        MemeInterpretation older = saveWithVotes("먼저 쓴 1점", 2, 1); // 1
        MemeInterpretation newer = saveWithVotes("나중 쓴 1점", 1, 0); // 1
        MemeInterpretation top = saveWithVotes("찬성 많음", 5, 0);   // 5

        PageResponse<LookupMemeInterpretationsResponse> page = interpretationService.getInterpretations(tmi.getId(), null, MemeInterpretationSort.TRUST, 0, 20);

        assertThat(page.content()).extracting(LookupMemeInterpretationsResponse::id)
                .containsExactly(top.getId(), newer.getId(), older.getId(), low.getId());
    }

    @Test
    @DisplayName("최신순이면 투표 수와 상관없이 나중에 쓴 의견이 먼저이고, 숨긴 의견은 빠진다")
    void 최신순_목록() {
        MemeInterpretation first = saveWithVotes("먼저 쓴 인기 의견", 5, 0);
        MemeInterpretation second = saveWithVotes("나중에 쓴 의견", 0, 2);
        saveWithVotes("숨긴 의견", 0, 0).hide();

        PageResponse<LookupMemeInterpretationsResponse> page =
                interpretationService.getInterpretations(tmi.getId(), null, MemeInterpretationSort.LATEST, 0, 20);

        assertThat(page.content()).extracting(LookupMemeInterpretationsResponse::id)
                .containsExactly(second.getId(), first.getId());
        assertThat(page.totalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("목록에 작성자 닉네임을 붙이고, 없는 회원은 '탈퇴한 회원'으로 보여 준다")
    void 작성자_닉네임() {
        saveWithVotes(writer, "밈장인 의견", 2, 0);
        saveWithVotes(reader, "TMI러 의견", 1, 0);
        saveWithVotes(UNKNOWN_USER, "탈퇴 회원 의견", 0, 0);

        PageResponse<LookupMemeInterpretationsResponse> page = interpretationService.getInterpretations(tmi.getId(), null, MemeInterpretationSort.TRUST, 0, 20);

        assertThat(page.content()).extracting(LookupMemeInterpretationsResponse::authorNickname)
                .containsExactly("밈장인", "TMI러", "탈퇴한 회원");
    }

    @Test
    @DisplayName("목록도 페이지 크기만큼 나눠서 보여 준다")
    void 목록_페이지() {
        for (int i = 0; i < 3; i++) {
            saveWithVotes("뜻" + i, 0, 0);
        }

        PageResponse<LookupMemeInterpretationsResponse> page = interpretationService.getInterpretations(tmi.getId(), null, MemeInterpretationSort.TRUST, 1, 2);

        assertThat(page.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    @DisplayName("의견과 문서에 댓글 수, 내 글인지(mine), 이미 신고했는지(accusedByMe)를 담는다. 비로그인이면 false")
    void 보는_사람_기준_값() {
        MemeInterpretation mine = saveWithVotes(reader, "내 의견", 1, 0);
        MemeInterpretation others = saveWithVotes(writer, "남의 의견", 0, 0);
        commentService.createComment(new CreateMemeCommentCommand(mine.getId(), null, writer, "댓글"));
        accuseService.accuseInterpretation(new CreateMemeAccuseCommand(others.getId(), reader, "hate", null));
        accuseService.accuseMeme(new CreateMemeAccuseCommand(tmi.getId(), reader, "hate", null));

        var list = interpretationService.getInterpretations(tmi.getId(), reader, MemeInterpretationSort.TRUST, 0, 20).content();
        assertThat(list).extracting(LookupMemeInterpretationsResponse::commentCount).containsExactly(1L, 0L);
        assertThat(list).extracting(LookupMemeInterpretationsResponse::mine).containsExactly(true, false);
        assertThat(list).extracting(LookupMemeInterpretationsResponse::accusedByMe).containsExactly(false, true);
        assertThat(interpretationService.getInterpretation(others.getId(), reader).accusedByMe()).isTrue();
        assertThat(interpretationService.getInterpretation(others.getId(), null).accusedByMe()).isFalse();

        assertThat(memeService.getMeme(tmi.getId(), reader).accusedByMe()).isTrue();
        assertThat(memeService.getMemesByWord("tmi", null, reader, 0, 20).content().get(0).accusedByMe()).isTrue();
        assertThat(memeService.getMeme(tmi.getId(), tmi.getUserId()).mine()).isTrue();
        assertThat(memeService.getMeme(tmi.getId(), null).accusedByMe()).isFalse();
    }

    @Test
    @DisplayName("없거나 숨김인 문서의 의견 목록은 MEME_NOT_FOUND")
    void 없는_문서_목록() {
        for (Long memeId : new Long[] {-1L, hidden.getId()}) {
            assertThatThrownBy(() -> interpretationService.getInterpretations(memeId, null, MemeInterpretationSort.TRUST, 0, 20))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("의견 하나를 작성자 닉네임과 함께 보여 주고, 없는 회원은 '탈퇴한 회원'으로 보여 준다")
    void 단건_조회() {
        MemeInterpretation mine = saveWithVotes(writer, "밈장인 의견", 3, 1);
        MemeInterpretation unknown = saveWithVotes(UNKNOWN_USER, "탈퇴 회원 의견", 0, 0);

        LookupInterpretationResponse found = interpretationService.getInterpretation(mine.getId(), null);

        assertThat(found.id()).isEqualTo(mine.getId());
        assertThat(found.memeId()).isEqualTo(tmi.getId());
        assertThat(found.authorNickname()).isEqualTo("밈장인");
        assertThat(found.meaning()).isEqualTo("밈장인 의견");
        assertThat(found.agreeCount()).isEqualTo(3);
        assertThat(found.disagreeCount()).isEqualTo(1);
        assertThat(found.myVote()).isNull();
        assertThat(interpretationService.getInterpretation(unknown.getId(), null).authorNickname())
                .isEqualTo("탈퇴한 회원");
    }

    @Test
    @DisplayName("없는 의견이나 숨김 문서의 의견은 하나만 볼 때도 MEME_INTERPRETATION_NOT_FOUND")
    void 없는_의견_단건() {
        MemeInterpretation inHidden =
                interpretationRepository.save(MemeInterpretation.create(hidden.getId(), writer, "뜻", "내용"));

        for (Long interpretationId : new Long[] {-1L, inHidden.getId()}) {
            assertThatThrownBy(() -> interpretationService.getInterpretation(interpretationId, reader))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        }
    }

    private MemeInterpretation saveWithVotes(String meaning, int agree, int disagree) {
        return saveWithVotes(writer, meaning, agree, disagree);
    }

    /** 투표 기능 전이라 찬성·반대 수는 필드에 직접 넣는다 */
    private MemeInterpretation saveWithVotes(Long userId, String meaning, int agree, int disagree) {
        MemeInterpretation interpretation = MemeInterpretation.create(tmi.getId(), userId, meaning, "내용");
        ReflectionTestUtils.setField(interpretation, "agreeCount", agree);
        ReflectionTestUtils.setField(interpretation, "disagreeCount", disagree);
        return interpretationRepository.save(interpretation);
    }

    @Test
    @DisplayName("로그인 회원이 의견 첫 페이지를 부르면 문서를 봤다고 알린다(최근 본 밈). 다음 페이지·비로그인은 알리지 않는다")
    void 문서_보기_알림() {
        interpretationService.getInterpretations(tmi.getId(), reader, MemeInterpretationSort.TRUST, 0, 20);
        interpretationService.getInterpretations(tmi.getId(), reader, MemeInterpretationSort.TRUST, 1, 20);
        interpretationService.getInterpretations(tmi.getId(), null, MemeInterpretationSort.TRUST, 0, 20);

        assertThat(events.stream(MemeViewedEvent.class)).containsExactly(new MemeViewedEvent(tmi.getId(), reader));
    }
}
