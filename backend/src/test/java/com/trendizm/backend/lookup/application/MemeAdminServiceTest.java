package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminStatsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummaryResponse;
import com.trendizm.backend.lookup.application.event.MemeTitleChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 밈 등록 관리: 숨긴 문서도 나오는 목록과 문서 수 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class MemeAdminServiceTest {

    private static final Long WRITER = 1L;

    @Autowired private MemeAdminService memeAdminService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;
    @Autowired private MemberRepository memberRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationEvents events;

    private Meme open;
    private Meme warned;
    private Meme hidden;

    /** 공개(TMI), 경고(억까), 숨김(100% 실화) 문서를 이 순서로 만든다 */
    @BeforeEach
    void setUp() {
        open = memeRepository.save(Meme.create("TMI", WRITER, "https://youtu.be/AbCdEf", "TMI 뜻"));
        warned = memeRepository.save(Meme.create("억까", WRITER, "https://www.example.com/Post/001", null));
        warned.warn();
        hidden = memeRepository.save(Meme.create("100% 실화", WRITER, "https://example.com/post/002", null));
        hidden.hide();
    }

    private List<Long> ids(String status, String keyword) {
        return memeAdminService.getMemes(status, keyword, 0, 20).content().stream().map(MemeAdminSummaryResponse::id).toList();
    }

    @Test
    @DisplayName("전체는 숨긴 문서까지 최신순으로 주고, 상태·원문 URL과 공개 의견 수를 붙인다(숨긴 의견은 세지 않는다)")
    void 전체_목록() {
        interpretationRepository.save(MemeInterpretation.create(open.getId(), WRITER, "너무 많은 정보", "설명"));
        interpretationRepository.save(MemeInterpretation.create(open.getId(), WRITER, "다른 뜻", "설명"));
        interpretationRepository.save(MemeInterpretation.create(open.getId(), WRITER, "나쁜 뜻", "설명")).hide();

        PageResponse<MemeAdminSummaryResponse> page = memeAdminService.getMemes("all", null, 0, 20);

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).extracting(MemeAdminSummaryResponse::status).containsExactly("hidden", "warned", "public");
        MemeAdminSummaryResponse tmi = page.content().get(2);
        assertThat(tmi.word()).isEqualTo("tmi");
        assertThat(tmi.title()).isEqualTo("TMI 뜻");
        assertThat(tmi.sourceUrl()).isEqualTo(open.getSourceUrl());
        assertThat(tmi.interpretationCount()).isEqualTo(2);
        assertThat(tmi.createdAt()).isNotNull();
        assertThat(page.content().get(0).interpretationCount()).isZero();
    }

    @Test
    @DisplayName("상태 필터: 공개 중에는 경고 문서도 들어가고, 숨김은 숨긴 문서만. 대소문자·앞뒤 공백은 무시한다")
    void 상태_필터() {
        assertThat(ids("visible", null)).containsExactly(warned.getId(), open.getId());
        assertThat(ids(" Hidden ", null)).containsExactly(hidden.getId());
    }

    @Test
    @DisplayName("상태가 없거나 정해진 값이 아니면 MEME_INVALID_STATUS_FILTER")
    void 잘못된_상태() {
        for (String status : new String[] {null, "", "public", "warned"}) {
            assertThatThrownBy(() -> memeAdminService.getMemes(status, null, 0, 20))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(MemeErrorCode.MEME_INVALID_STATUS_FILTER);
        }
    }

    @Test
    @DisplayName("검색: 단어나 원문 URL 일부로 찾는다. 대소문자는 구분하지 않고, 상태 필터와 함께 쓸 수 있다")
    void 검색() {
        assertThat(ids("all", "Tm")).containsExactly(open.getId());
        assertThat(ids("all", "example.com/post")).containsExactly(hidden.getId(), warned.getId());
        assertThat(ids("visible", "example.com/post")).containsExactly(warned.getId());
        assertThat(ids("hidden", "억까")).isEmpty();
    }

    @Test
    @DisplayName("검색: 커뮤니티 글 주소를 넣으면 주소 모양(PC·모바일)과 관계없이 그 글의 문서를 찾는다")
    void 커뮤니티_글_주소_검색() {
        Meme dc = memeRepository.save(Meme.create("킹받네", 1L, "https://m.dcinside.com/board/neologism/189", null));

        assertThat(ids("all", "https://gall.dcinside.com/mgallery/board/view/?id=neologism&no=189")).containsExactly(dc.getId());
        assertThat(ids("all", "m.dcinside.com/board/neologism/189")).containsExactly(dc.getId());
        assertThat(ids("all", "킹받")).containsExactly(dc.getId());
        assertThat(ids("all", "https://m.dcinside.com/board/neologism/190")).isEmpty();
    }

    @Test
    @DisplayName("검색: 대소문자를 구분하는 주소 조각(보배드림 No=, 블라인드 글 id)이 든 커뮤니티 글 주소로도 찾는다")
    void 대소문자_든_글_주소_검색() {
        Meme bobae = memeRepository.save(Meme.create("보배말", 1L,
                "https://m.bobaedream.co.kr/board/bbs_view/freeb/3467812", null));
        Meme blind = memeRepository.save(Meme.create("블라말", 1L, "https://www.teamblind.com/kr/post/AbCd12", null));

        assertThat(ids("all", "https://www.bobaedream.co.kr/view?code=freeb&No=3467812")).containsExactly(bobae.getId());
        assertThat(ids("all", "\u200Bwww.teamblind.com/kr/post/제목-AbCd12")).containsExactly(blind.getId());
        assertThat(ids("all", "https://www.teamblind.com/kr/post/abcd12")).isEmpty();
        assertThat(memeAdminService.getMemesIn(List.of(bobae.getId(), blind.getId()),
                "https://www.bobaedream.co.kr/view?code=freeb&No=3467812", 0, 20).content())
                .extracting(MemeAdminSummaryResponse::id).containsExactly(bobae.getId());
    }

    @Test
    @DisplayName("검색: 저장된 주소와 모양이 다른 공유 링크로도 찾는다")
    void 공유_링크_검색() {
        assertThat(ids("all", "https://www.youtube.com/watch?v=AbCdEf&feature=shared")).containsExactly(open.getId());
        assertThat(ids("all", "http://www.example.com/Post/001/?utm_source=x")).containsExactly(warned.getId());
    }

    @Test
    @DisplayName("검색: https:// 없이 붙여 넣은 주소로도 찾는다")
    void 스킴_없는_주소_검색() {
        assertThat(ids("all", "youtu.be/AbCdEf")).containsExactly(open.getId());
        assertThat(ids("all", "www.youtube.com/watch?v=AbCdEf&feature=shared")).containsExactly(open.getId());
        assertThat(ids("all", " www.example.com/Post/001/ ")).containsExactly(warned.getId());
        assertThat(ids("all", "watch?v=AbC")).containsExactly(open.getId());
    }

    @Test
    @DisplayName("검색: 복사할 때 딸려 온 보이지 않는 문자(NBSP, 폭 없는 공백, BOM)가 주소에 섞여도 찾는다")
    void 보이지_않는_문자가_섞인_주소_검색() {
        assertThat(ids("all", "\u00A0youtu.be/AbCdEf")).containsExactly(open.getId());
        assertThat(ids("all", "https://youtu.be/AbCdEf\u200B")).containsExactly(open.getId());
        assertThat(ids("all", "\uFEFFwww.example.com/Post/001")).containsExactly(warned.getId());
        assertThat(ids("all", "https://youtu.be/Ab\u200BCdEf\u00A0")).containsExactly(open.getId());
    }

    @Test
    @DisplayName("검색: 쓰다 만 주소(www., https://www.)는 정규화하면 빈 글자가 되지만 모든 문서를 주지 않는다")
    void 쓰다_만_주소_검색() {
        assertThat(ids("all", "www.")).isEmpty();
        assertThat(ids("all", "https://www.")).isEmpty();
        assertThat(ids("all", "m.")).isEmpty();
    }

    @Test
    @DisplayName("검색: %와 _는 글자 그대로 찾고, 공백이나 보이지 않는 문자만 있으면 거르지 않는다")
    void 특수_검색어() {
        assertThat(ids("all", "100%")).containsExactly(hidden.getId());
        assertThat(ids("all", "_")).isEmpty();
        assertThat(ids("all", "  ")).hasSize(3);
        assertThat(ids("visible", "​")).hasSize(2);
    }

    @Test
    @DisplayName("페이지로 나눠 주고 전체 수는 조건에 맞는 문서 수다")
    void 페이지() {
        PageResponse<MemeAdminSummaryResponse> second = memeAdminService.getMemes("all", null, 1, 2);

        assertThat(second.content()).extracting(MemeAdminSummaryResponse::id).containsExactly(open.getId());
        assertThat(second.totalElements()).isEqualTo(3);
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    @DisplayName("문서 수: 경고 문서는 공개 중에 넣어 센다")
    void 문서_수() {
        assertThat(memeAdminService.getStats()).isEqualTo(new MemeAdminStatsResponse(3, 2, 1));
    }

    @Test
    @DisplayName("id로 고른 목록(AI 확인 필요): 숨긴 문서까지 최신순으로 주고, 지운 문서·없는 id는 빼며, 검색어와 페이지를 적용한다")
    void id로_고른_목록() {
        Meme deleted = memeRepository.save(Meme.create("지운말", WRITER, "https://example.com/post/003", null));
        deleted.markDeleted(LocalDateTime.now());
        List<Long> chosen = List.of(open.getId(), hidden.getId(), deleted.getId(), 9_999L);

        PageResponse<MemeAdminSummaryResponse> all = memeAdminService.getMemesIn(chosen, null, 0, 20);
        PageResponse<MemeAdminSummaryResponse> second = memeAdminService.getMemesIn(chosen, null, 1, 1);

        assertThat(all.content()).extracting(MemeAdminSummaryResponse::id).containsExactly(hidden.getId(), open.getId());
        assertThat(all.totalElements()).isEqualTo(2);
        assertThat(second.content()).extracting(MemeAdminSummaryResponse::id).containsExactly(open.getId());
        assertThat(second.hasNext()).isFalse();
        assertThat(memeAdminService.getMemesIn(chosen, " tm ", 0, 20).content()).extracting(MemeAdminSummaryResponse::id)
                .containsExactly(open.getId());
        assertThat(memeAdminService.getMemesIn(chosen, "youtu.be/abcdef", 0, 20).content()).extracting(MemeAdminSummaryResponse::id)
                .containsExactly(open.getId());
        assertThat(memeAdminService.getMemesIn(List.of(), null, 0, 20).content()).isEmpty();
    }

    @Test
    @DisplayName("출처 제목: 앞뒤 공백을 지우고 비우거나 보이지 않는 글자만 있으면 null. 단어·출처 주소는 그대로. 숨긴 문서와 경고 문서도 된다")
    void 제목_변경() {
        String word = hidden.getWord();
        String sourceUrl = hidden.getSourceUrl();

        MemeAdminSummaryResponse hiddenTitle = memeAdminService.changeTitle(hidden.getId(), "  숨긴 제목  ");
        MemeAdminSummaryResponse warnedTitle = memeAdminService.changeTitle(warned.getId(), "경고 제목");
        MemeAdminSummaryResponse cleared = memeAdminService.changeTitle(open.getId(), "   ");
        // 보이지 않는 글자(NBSP·폭 없는 공백)만 있어도 제목 없음
        assertThat(memeAdminService.changeTitle(open.getId(), "\u00A0\u200B").title()).isNull();

        entityManager.flush();
        entityManager.clear();
        Meme reloaded = memeRepository.findById(hidden.getId()).orElseThrow();
        assertThat(reloaded.getTitle()).isEqualTo("숨긴 제목");
        assertThat(reloaded.getWord()).isEqualTo(word);
        assertThat(reloaded.getSourceUrl()).isEqualTo(sourceUrl);
        assertThat(reloaded.getStatus()).isEqualTo(MemeStatus.HIDDEN);
        assertThat(hiddenTitle.title()).isEqualTo("숨긴 제목");
        assertThat(hiddenTitle.word()).isEqualTo(word);
        assertThat(hiddenTitle.sourceUrl()).isEqualTo(sourceUrl);
        assertThat(hiddenTitle.status()).isEqualTo("hidden");
        assertThat(memeRepository.findById(warned.getId()).orElseThrow().getTitle()).isEqualTo("경고 제목");
        assertThat(warnedTitle.status()).isEqualTo("warned");
        assertThat(memeRepository.findById(open.getId()).orElseThrow().getTitle()).isNull();
        assertThat(cleared.title()).isNull();
        assertThat(memeAdminService.changeTitle(open.getId(), null).title()).isNull();
        // 바꿀 때마다 임베딩을 다시 만들라는 이벤트가 나간다(제목이 임베딩 텍스트에 들어간다)
        assertThat(events.stream(MemeTitleChangedEvent.class)).extracting(MemeTitleChangedEvent::memeId)
                .containsExactly(hidden.getId(), warned.getId(), open.getId(), open.getId(), open.getId());
    }

    @Test
    @DisplayName("지운 문서와 없는 문서의 제목 변경은 MEME_NOT_FOUND이고 제목은 바뀌지 않는다")
    void 제목_없는_문서() {
        Meme deleted = memeRepository.save(Meme.create("지운제목", WRITER, "https://example.com/post/title", "옛 제목"));
        deleted.markDeleted(LocalDateTime.now());

        assertThatThrownBy(() -> memeAdminService.changeTitle(deleted.getId(), "새 제목"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        assertThatThrownBy(() -> memeAdminService.changeTitle(-1L, "새 제목"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        assertThat(memeRepository.findById(deleted.getId()).orElseThrow().getTitle()).isEqualTo("옛 제목");
        assertThat(events.stream(MemeTitleChangedEvent.class)).isEmpty();
    }

    @Test
    @DisplayName("의견은 숨긴 것을 포함하고 지운 것은 빼며, 신뢰도순이다. aiReviewed는 공개 상위 3개만 true")
    void 관리자_의견_목록() {
        Member writer = memberRepository.save(Member.create("opinion-a@test.com", "encoded", "의견작성", false));
        Member other = memberRepository.save(Member.create("opinion-b@test.com", "encoded", "다른작성", false));
        MemeInterpretation low = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), writer.getId(), "낮은 뜻", "낮은 내용"));
        MemeInterpretation mid = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), writer.getId(), "중간 뜻", "중간 내용"));
        MemeInterpretation high = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), other.getId(), "높은 뜻", "높은 내용"));
        MemeInterpretation tiedOlder = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), writer.getId(), "같은 뜻 먼저", "먼저"));
        MemeInterpretation tiedNewer = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), writer.getId(), "같은 뜻 나중", "나중"));
        MemeInterpretation hiddenOpinion = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), writer.getId(), "숨긴 뜻", "숨긴 내용"));
        hiddenOpinion.hide();
        MemeInterpretation deleted = interpretationRepository.save(
                MemeInterpretation.create(open.getId(), writer.getId(), "지운 뜻", "지운 내용"));
        deleted.markDeleted(LocalDateTime.now());
        entityManager.flush();

        interpretationRepository.addVoteCounts(low.getId(), 1, 0);
        interpretationRepository.addVoteCounts(mid.getId(), 3, 0);
        interpretationRepository.addVoteCounts(high.getId(), 5, 0);
        interpretationRepository.addVoteCounts(tiedOlder.getId(), 2, 0);
        interpretationRepository.addVoteCounts(tiedNewer.getId(), 2, 0);
        interpretationRepository.addVoteCounts(hiddenOpinion.getId(), 9, 0);

        List<AdminMemeInterpretationsResponse> rows = memeAdminService.getInterpretations(open.getId());

        assertThat(rows).extracting(AdminMemeInterpretationsResponse::meaning)
                .containsExactly("숨긴 뜻", "높은 뜻", "중간 뜻", "같은 뜻 나중", "같은 뜻 먼저", "낮은 뜻");
        assertThat(rows).extracting(AdminMemeInterpretationsResponse::aiReviewed)
                .containsExactly(false, true, true, true, false, false);
        assertThat(rows.getFirst().status()).isEqualTo("hidden");
        assertThat(rows.getFirst().agreeCount()).isEqualTo(9);
        assertThat(rows.getFirst().authorNickname()).isEqualTo("의견작성");
        assertThat(rows.get(1).authorNickname()).isEqualTo("다른작성");
        assertThat(rows.get(1).content()).isEqualTo("높은 내용");
        assertThat(rows.get(1).createdAt()).isNotNull();
    }

    @Test
    @DisplayName("의견은 신뢰도순으로 최대 50개다. 관리자가 숨긴 문서도 주고, 없거나 지운 문서는 MEME_NOT_FOUND")
    void 의견_상한과_문서_상태() {
        Meme many = memeRepository.save(Meme.create("오십의견", WRITER, "https://example.com/post/fifty", null));
        List<MemeInterpretation> saved = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            saved.add(interpretationRepository.save(MemeInterpretation.create(many.getId(), WRITER, "뜻" + i, "내용")));
        }
        entityManager.flush();
        for (int i = 1; i < saved.size(); i++) {
            interpretationRepository.addVoteCounts(saved.get(i).getId(), i, 0);
        }

        List<AdminMemeInterpretationsResponse> rows = memeAdminService.getInterpretations(many.getId());

        assertThat(rows).hasSize(50);
        assertThat(rows.getFirst().meaning()).isEqualTo("뜻50");
        assertThat(rows).extracting(AdminMemeInterpretationsResponse::meaning).doesNotContain("뜻0");
        assertThat(rows).filteredOn(AdminMemeInterpretationsResponse::aiReviewed).hasSize(3);

        interpretationRepository.save(MemeInterpretation.create(hidden.getId(), WRITER, "숨긴 문서 뜻", "내용"));
        assertThat(memeAdminService.getInterpretations(hidden.getId()))
                .extracting(AdminMemeInterpretationsResponse::meaning)
                .containsExactly("숨긴 문서 뜻");

        Meme deleted = memeRepository.save(Meme.create("지운의견문서", WRITER, "https://example.com/post/gone", null));
        deleted.markDeleted(LocalDateTime.now());
        assertThatThrownBy(() -> memeAdminService.getInterpretations(deleted.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        assertThatThrownBy(() -> memeAdminService.getInterpretations(-1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
    }

    @Test
    @DisplayName("관리자 의견 응답에 예문을 담는다. 없으면 빈 배열")
    void 관리자_의견_예문() {
        interpretationRepository.save(
                MemeInterpretation.create(open.getId(), WRITER, "예문 뜻", "내용", List.of("하나", "둘")));
        interpretationRepository.save(MemeInterpretation.create(open.getId(), WRITER, "없는 뜻", "내용"));

        List<AdminMemeInterpretationsResponse> rows = memeAdminService.getInterpretations(open.getId());

        assertThat(rows).filteredOn(row -> row.meaning().equals("예문 뜻"))
                .extracting(AdminMemeInterpretationsResponse::examples)
                .containsExactly(List.of("하나", "둘"));
        assertThat(rows).filteredOn(row -> row.meaning().equals("없는 뜻"))
                .extracting(AdminMemeInterpretationsResponse::examples)
                .containsExactly(List.of());
    }
}
