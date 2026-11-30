package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAccuseSummary;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.Map;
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
class MemeAccuseAdminServiceTest {

    private static final Long CREATOR = 1L;
    private static final Long WRITER = 2L;
    private static final Long COMMENTER = 3L;

    @Autowired
    private MemeModerationService moderationService;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private MemeCommentRepository commentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Meme tmi;
    private Meme warned;
    private MemeInterpretation opinion;
    private MemeComment comment;
    private MemeComment reply;

    /** 공개 문서 tmi(의견 1개, 댓글·대댓글)와 경고 문서 알잘딱깔센 */
    @BeforeEach
    void setUp() {
        tmi = memeRepository.save(Meme.create("TMI", CREATOR, "https://youtu.be/tmi01", "TMI 뜻"));
        warned = Meme.create("알잘딱깔센", CREATOR, "https://example.com/warned", null);
        warned.warn();
        memeRepository.save(warned);
        opinion = interpretationRepository.save(MemeInterpretation.create(tmi.getId(), WRITER, "너무 많은 정보", "설명입니다"));
        comment = commentRepository.save(MemeComment.create(opinion.getId(), null, COMMENTER, "댓글 내용"));
        reply = commentRepository.save(MemeComment.create(opinion.getId(), comment.getId(), COMMENTER, "대댓글 내용"));
    }

    private void accuse(String target, Long targetId, Long userId, String reason) {
        accuseService.accuse(new CreateAccuseCommand(target, targetId, null, userId, reason, null));
    }

    private static void assertError(ThrowingCallable call, MemeErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(code);
    }

    @Test
    @DisplayName("문서 신고 목록: 신고 많은 순으로 단어·출처·제목·상태(경고 포함)·처음 만든 회원을 붙인다")
    void 문서_목록() {
        accuse(Meme.TABLE_NAME, warned.getId(), 7L, "hate");
        accuse(Meme.TABLE_NAME, warned.getId(), 8L, "hate");
        accuse(Meme.TABLE_NAME, tmi.getId(), 7L, "ad");

        PageResponse<MemeAccuseSummary> page = moderationService.getAccusedTargets("memes", 0, 20);

        assertThat(page.content()).extracting(MemeAccuseSummary::targetId).containsExactly(warned.getId(), tmi.getId());
        MemeAccuseSummary first = page.content().get(0);
        assertThat(first.type()).isEqualTo("memes");
        assertThat(first.openCount()).isEqualTo(2);
        assertThat(first.reasonCounts()).containsExactly(Map.entry("hate", 2L));
        assertThat(first.word()).isEqualTo("알잘딱깔센");
        assertThat(first.memeId()).isEqualTo(warned.getId());
        assertThat(first.status()).isEqualTo("warned");
        assertThat(first.authorId()).isEqualTo(CREATOR);
        MemeAccuseSummary second = page.content().get(1);
        assertThat(second.sourceUrl()).isEqualTo(tmi.getSourceUrl());
        assertThat(second.text()).isEqualTo("TMI 뜻");
        assertThat(second.status()).isEqualTo("public");
    }

    @Test
    @DisplayName("의견 신고 목록: 의견의 문서(단어·출처)와 뜻·설명, 작성자를 붙이고, 숨긴 의견도 대기 신고가 있으면 나온다")
    void 의견_목록() {
        accuse(MemeInterpretation.TABLE_NAME, opinion.getId(), 7L, "false_info");
        opinion.hide();

        MemeAccuseSummary summary = moderationService.getAccusedTargets("interpretations", 0, 20).content().get(0);

        assertThat(summary.targetId()).isEqualTo(opinion.getId());
        assertThat(summary.memeId()).isEqualTo(tmi.getId());
        assertThat(summary.word()).isEqualTo(tmi.getWord());
        assertThat(summary.text()).isEqualTo("너무 많은 정보\n\n설명입니다");
        assertThat(summary.status()).isEqualTo("hidden");
        assertThat(summary.authorId()).isEqualTo(WRITER);
    }

    @Test
    @DisplayName("댓글 신고 목록: 대댓글도 comments에 들어가고, 의견을 거쳐 문서 정보를 붙인다. 삭제된 댓글은 deleted")
    void 댓글_목록() {
        accuse(MemeComment.TABLE_NAME, reply.getId(), 7L, "hate");
        accuse(MemeComment.TABLE_NAME, reply.getId(), 8L, "hate");
        accuse(MemeComment.TABLE_NAME, comment.getId(), 7L, "hate");
        comment.markDeleted();

        PageResponse<MemeAccuseSummary> page = moderationService.getAccusedTargets(" Comments ", 0, 20);

        assertThat(page.content()).extracting(MemeAccuseSummary::targetId).containsExactly(reply.getId(), comment.getId());
        assertThat(page.content()).extracting(MemeAccuseSummary::word).containsOnly(tmi.getWord());
        assertThat(page.content()).extracting(MemeAccuseSummary::text).containsExactly("대댓글 내용", "댓글 내용");
        assertThat(page.content()).extracting(MemeAccuseSummary::status).containsExactly("public", "deleted");
        assertThat(page.content()).extracting(MemeAccuseSummary::authorId).containsOnly(COMMENTER);
    }

    @Test
    @DisplayName("대상 행을 찾지 못하면 신고 정보만 채우고 밈 정보는 null이다")
    void 대상_없음() {
        accuse(Meme.TABLE_NAME, -1L, 7L, "hate");

        MemeAccuseSummary summary = moderationService.getAccusedTargets("memes", 0, 20).content().get(0);

        assertThat(summary.openCount()).isEqualTo(1);
        assertThat(summary.word()).isNull();
        assertThat(summary.status()).isNull();
    }

    @Test
    @DisplayName("대상 하나의 대기 신고를 신고한 회원 id와 함께 준다")
    void 신고_상세() {
        accuse(Meme.TABLE_NAME, tmi.getId(), 7L, "hate");
        accuse(Meme.TABLE_NAME, tmi.getId(), 8L, "ad");

        assertThat(moderationService.getOpenAccuses("memes", tmi.getId()))
                .extracting(AccuseDetailResponse::userId).containsExactly(7L, 8L);
    }

    @Test
    @DisplayName("기각하면 대상 상태는 그대로 두고 대기 신고만 닫혀 목록에서 빠진다")
    void 기각() {
        accuse(Meme.TABLE_NAME, warned.getId(), 7L, "hate");
        accuse(Meme.TABLE_NAME, tmi.getId(), 7L, "hate");

        moderationService.dismissAccuses("memes", warned.getId());

        assertThat(moderationService.getAccusedTargets("memes", 0, 20).content())
                .extracting(MemeAccuseSummary::targetId).containsExactly(tmi.getId());
        assertThat(memeRepository.findById(warned.getId())).get().extracting(Meme::isWarned).isEqualTo(true);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target_id = ? AND closed_at IS NOT NULL", Long.class,
                warned.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("기각할 대기 신고가 없으면 MEME_ACCUSE_NOT_FOUND. 다른 종류의 같은 id 신고는 닫지 않는다")
    void 기각_신고_없음() {
        accuse(MemeComment.TABLE_NAME, tmi.getId(), 7L, "hate");

        assertError(() -> moderationService.dismissAccuses("memes", tmi.getId()), MemeErrorCode.MEME_ACCUSE_NOT_FOUND);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses WHERE closed_at IS NULL", Long.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("type이 memes, interpretations, comments가 아니면 MEME_INVALID_ACCUSE_TYPE (테이블 이름도 받지 않는다)")
    void 잘못된_종류() {
        for (String type : new String[] {"items", "meme_comments", "", null}) {
            assertError(() -> moderationService.getAccusedTargets(type, 0, 20), MemeErrorCode.MEME_INVALID_ACCUSE_TYPE);
            assertError(() -> moderationService.getOpenAccuses(type, 1L), MemeErrorCode.MEME_INVALID_ACCUSE_TYPE);
            assertError(() -> moderationService.dismissAccuses(type, 1L), MemeErrorCode.MEME_INVALID_ACCUSE_TYPE);
        }
    }
}
