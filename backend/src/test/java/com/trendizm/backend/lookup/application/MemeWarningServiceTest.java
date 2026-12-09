package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.lookup.application.dto.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.dto.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.MemeListQuery;
import com.trendizm.backend.lookup.application.dto.MemeResponse;
import com.trendizm.backend.lookup.application.dto.MemeSummaryResponse;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.MemeSort;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class MemeWarningServiceTest {

    private static final Long REPORTER = 7L;

    @Autowired
    private MemeModerationService moderationService;

    @Autowired
    private MemeService memeService;

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeAccuseService accuseService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Meme youtube;
    private Meme instagram;
    private Meme hiddenSource;
    private Meme otherWord;

    /** 단어 "tmi"의 출처 세 개(하나는 숨김)와 다른 단어 문서 하나. 테스트가 끝나면 롤백된다 */
    @BeforeEach
    void setUp() {
        youtube = memeRepository.save(Meme.create("TMI", 1L, "https://youtu.be/tmi01", null));
        instagram = memeRepository.save(Meme.create("TMI", 1L, "https://www.instagram.com/p/tmi/", null));
        hiddenSource = Meme.create("TMI", 1L, "https://example.com/bad", null);
        hiddenSource.hide();
        memeRepository.save(hiddenSource);
        otherWord = memeRepository.save(Meme.create("알잘딱깔센", 1L, "https://youtu.be/al01", null));
    }

    private MemeStatus status(Meme meme) {
        entityManager.flush();
        return MemeStatus.valueOf(jdbcTemplate.queryForObject(
                "SELECT status FROM memes WHERE id = ?", String.class, meme.getId()));
    }

    private long openAccuses(Meme meme) {
        entityManager.flush();
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = 'memes' AND target_id = ? AND closed_at IS NULL",
                Long.class, meme.getId());
    }

    @Test
    @DisplayName("단어에 경고를 걸면 같은 단어의 공개 문서가 모두 경고 상태가 된다. 숨긴 문서와 다른 단어는 그대로다")
    void 경고_걸기() {
        moderationService.changeWordStatus("TMI", "warned");

        assertThat(status(youtube)).isEqualTo(MemeStatus.WARNED);
        assertThat(status(instagram)).isEqualTo(MemeStatus.WARNED);
        assertThat(status(hiddenSource)).isEqualTo(MemeStatus.HIDDEN);
        assertThat(status(otherWord)).isEqualTo(MemeStatus.PUBLIC);
    }

    @Test
    @DisplayName("단어는 저장할 때와 같이 정규화해서 찾는다(전각·대문자·폭 없는 공백)")
    void 경고_단어_정규화() {
        moderationService.changeWordStatus("ＴＭ​Ｉ", "WARNED");

        assertThat(status(youtube)).isEqualTo(MemeStatus.WARNED);
    }

    @Test
    @DisplayName("경고 문서도 검색·목록·단어별·단건 조회에 그대로 나오고 warned가 true다")
    void 경고_문서_조회() {
        // 문서 목록에는 공개 의견이 있는 문서만 나온다
        for (Meme meme : new Meme[] {youtube, instagram, hiddenSource, otherWord}) {
            entityManager.persist(MemeInterpretation.create(meme.getId(), 1L, "뜻", "내용"));
        }
        moderationService.changeWordStatus("tmi", "warned");
        entityManager.flush();
        entityManager.clear();

        assertThat(memeService.getMemes(new MemeListQuery(null, MemeSite.ALL, MemeSort.LATEST, 0, 10)).content())
                .extracting(MemeSummaryResponse::id, MemeSummaryResponse::warned)
                .contains(org.assertj.core.groups.Tuple.tuple(youtube.getId(), true),
                        org.assertj.core.groups.Tuple.tuple(otherWord.getId(), false))
                .extracting(tuple -> tuple.toList().get(0))
                .doesNotContain(hiddenSource.getId());
        assertThat(memeService.getMemes(new MemeListQuery("tm", MemeSite.ALL, MemeSort.LATEST, 0, 10)).content())
                .extracting(MemeSummaryResponse::id)
                .containsExactlyInAnyOrder(youtube.getId(), instagram.getId());
        assertThat(memeService.getMemesByWord("TMI", null, null, 0, 10).content()).extracting(MemeResponse::warned)
                .containsExactly(true, true);
        assertThat(memeService.getMemesByWord("TMI", "https://youtu.be/tmi01", null, 0, 10).content())
                .extracting(MemeResponse::id).containsExactly(youtube.getId());
        assertThat(memeService.getMeme(youtube.getId(), null).warned()).isTrue();
    }

    @Test
    @DisplayName("경고를 풀면 경고 문서만 공개로 돌아가고 숨긴 문서는 그대로다")
    void 경고_풀기() {
        moderationService.changeWordStatus("tmi", "warned");
        moderationService.changeWordStatus("tmi", "public");

        assertThat(status(youtube)).isEqualTo(MemeStatus.PUBLIC);
        assertThat(status(instagram)).isEqualTo(MemeStatus.PUBLIC);
        assertThat(status(hiddenSource)).isEqualTo(MemeStatus.HIDDEN);
    }

    @Test
    @DisplayName("경고를 걸면 그 단어 문서들의 대기 신고를 닫고, 풀 때는 닫지 않는다. 다른 단어 신고는 그대로다")
    void 경고_신고_닫기() {
        accuseService.accuseMeme(new CreateMemeAccuseCommand(youtube.getId(), REPORTER, "hate", null));
        accuseService.accuseMeme(new CreateMemeAccuseCommand(otherWord.getId(), REPORTER, "hate", null));

        moderationService.changeWordStatus("tmi", "warned");
        assertThat(openAccuses(youtube)).isZero();
        assertThat(openAccuses(otherWord)).isEqualTo(1);

        accuseService.accuseMeme(new CreateMemeAccuseCommand(instagram.getId(), REPORTER, "hate", null));
        moderationService.changeWordStatus("tmi", "public");
        assertThat(openAccuses(instagram)).isEqualTo(1);
    }

    @Test
    @DisplayName("상태 값이 public·warned가 아니면 MEME_INVALID_WORD_STATUS, 문서가 없는 단어면 MEME_NOT_FOUND")
    void 경고_잘못된_요청() {
        assertError(() -> moderationService.changeWordStatus("tmi", "hidden"), MemeErrorCode.MEME_INVALID_WORD_STATUS);
        assertError(() -> moderationService.changeWordStatus("tmi", null), MemeErrorCode.MEME_INVALID_WORD_STATUS);
        assertError(() -> moderationService.changeWordStatus("없는단어", "warned"), MemeErrorCode.MEME_NOT_FOUND);
    }

    @Test
    @DisplayName("경고가 걸린 단어로 새 출처의 문서가 만들어지면 경고를 물려받고, 경고 없는 단어는 공개로 만들어진다")
    void 새_문서_경고_상속() {
        moderationService.changeWordStatus("tmi", "warned");

        Long warnedNew = interpretationService.createInterpretation(new CreateMemeInterpretationCommand(
                "tmi", 2L, "뜻", "내용", "https://www.tiktok.com/@a/video/1", null)).memeId();
        Long publicNew = interpretationService.createInterpretation(new CreateMemeInterpretationCommand(
                "알잘딱깔센", 2L, "뜻", "내용", "https://www.tiktok.com/@a/video/2", null)).memeId();

        assertThat(memeService.getMeme(warnedNew, null).warned()).isTrue();
        assertThat(memeService.getMeme(publicNew, null).warned()).isFalse();
    }

    @Test
    @DisplayName("문서를 숨기면 그 문서만 숨기고 대기 신고를 닫는다. 숨김을 풀면 단어 경고가 있으면 경고로, 없으면 공개로 돌아간다")
    void 문서_숨김() {
        accuseService.accuseMeme(new CreateMemeAccuseCommand(youtube.getId(), REPORTER, "sexual", null));

        moderationService.changeMemeVisibility(youtube.getId(), true, "hate");
        assertThat(status(youtube)).isEqualTo(MemeStatus.HIDDEN);
        assertThat(status(instagram)).isEqualTo(MemeStatus.PUBLIC);
        assertThat(openAccuses(youtube)).isZero();
        assertError(() -> memeService.getMeme(youtube.getId(), null), MemeErrorCode.MEME_NOT_FOUND);

        moderationService.changeMemeVisibility(youtube.getId(), false, null);
        assertThat(status(youtube)).isEqualTo(MemeStatus.PUBLIC);

        moderationService.changeWordStatus("tmi", "warned");
        moderationService.changeMemeVisibility(hiddenSource.getId(), false, null);
        assertThat(status(hiddenSource)).isEqualTo(MemeStatus.WARNED);
    }

    @Test
    @DisplayName("없는 문서면 MEME_NOT_FOUND")
    void 문서_숨김_없음() {
        assertError(() -> moderationService.changeMemeVisibility(Long.MAX_VALUE, true, "hate"), MemeErrorCode.MEME_NOT_FOUND);
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}
