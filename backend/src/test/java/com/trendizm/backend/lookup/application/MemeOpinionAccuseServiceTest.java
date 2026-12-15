package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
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
class MemeOpinionAccuseServiceTest {

    /** 신고하는 회원 */
    private static final Long USER = 7L;
    /** 의견 작성자 */
    private static final Long WRITER = 2L;
    /** 댓글 작성자 */
    private static final Long COMMENTER = 3L;

    @Autowired
    private MemeAccuseService memeAccuseService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private MemeCommentRepository commentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MemeInterpretation opinion;
    private MemeInterpretation hiddenOpinion;
    private MemeInterpretation opinionOfHiddenMeme;
    private MemeComment comment;
    private MemeComment reply;
    private MemeComment deletedComment;
    private MemeComment commentOfHiddenOpinion;

    /**
     * 공개 문서 TMI의 공개 의견(댓글·대댓글·삭제된 댓글)과 숨긴 의견(댓글), 숨긴 문서의 의견.
     * 테스트가 끝나면 롤백된다
     */
    @BeforeEach
    void setUp() {
        Meme tmi = memeRepository.save(Meme.create("TMI", 1L, "https://youtu.be/tmi01", null));
        Meme hiddenMeme = Meme.create("알숨김", 1L, "https://example.com/hidden", null);
        hiddenMeme.hide();
        memeRepository.save(hiddenMeme);

        opinion = interpretationRepository.save(MemeInterpretation.create(tmi.getId(), WRITER, "너무 많은 정보", "내용"));
        hiddenOpinion = MemeInterpretation.create(tmi.getId(), WRITER, "숨긴 의견", "내용");
        hiddenOpinion.hide();
        interpretationRepository.save(hiddenOpinion);
        opinionOfHiddenMeme = interpretationRepository.save(
                MemeInterpretation.create(hiddenMeme.getId(), WRITER, "숨긴 문서의 의견", "내용"));

        comment = commentRepository.save(MemeComment.create(opinion.getId(), null, COMMENTER, "댓글"));
        reply = commentRepository.save(MemeComment.create(opinion.getId(), comment.getId(), COMMENTER, "대댓글"));
        deletedComment = MemeComment.create(opinion.getId(), null, COMMENTER, "지운 댓글");
        deletedComment.markDeleted();
        commentRepository.save(deletedComment);
        commentOfHiddenOpinion = commentRepository.save(MemeComment.create(hiddenOpinion.getId(), null, COMMENTER, "댓글"));
    }

    private static CreateMemeAccuseCommand command(Long targetId, Long userId) {
        return new CreateMemeAccuseCommand(targetId, userId, "hate", "비하 표현");
    }

    @Test
    @DisplayName("공개 의견을 신고하면 대상은 meme_interpretations, 신고받은 회원은 의견 작성자로 저장된다")
    void 의견_신고() {
        memeAccuseService.accuseInterpretation(command(opinion.getId(), USER));

        assertThat(MemeInterpretation.TABLE_NAME).isEqualTo("meme_interpretations");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = 'meme_interpretations' AND target_id = ? "
                        + "AND user_id = ? AND target_user_id = ?",
                Long.class, opinion.getId(), USER, WRITER)).isEqualTo(1);
    }

    @Test
    @DisplayName("없거나 숨긴 의견, 숨긴 문서의 의견은 MEME_INTERPRETATION_NOT_FOUND이고 신고가 저장되지 않는다")
    void 의견_없음() {
        for (Long id : new Long[] {hiddenOpinion.getId(), opinionOfHiddenMeme.getId(), Long.MAX_VALUE}) {
            assertError(() -> memeAccuseService.accuseInterpretation(command(id, USER)),
                    MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        }
        assertThat(countAccuses()).isZero();
    }

    @Test
    @DisplayName("의견 작성자는 자기 의견을 신고할 수 없다 (ACCUSE_OWN_TARGET)")
    void 자기_의견() {
        assertError(() -> memeAccuseService.accuseInterpretation(command(opinion.getId(), WRITER)),
                AccuseErrorCode.ACCUSE_OWN_TARGET);
        assertThat(countAccuses()).isZero();
    }

    @Test
    @DisplayName("댓글과 대댓글을 신고하면 대상은 meme_comments, 신고받은 회원은 댓글 작성자로 저장된다")
    void 댓글_신고() {
        memeAccuseService.accuseComment(command(comment.getId(), USER));
        memeAccuseService.accuseComment(command(reply.getId(), USER));

        assertThat(MemeComment.TABLE_NAME).isEqualTo("meme_comments");
        assertThat(jdbcTemplate.queryForList(
                "SELECT target_id FROM accuses WHERE target = 'meme_comments' AND user_id = ? AND target_user_id = ? "
                        + "ORDER BY target_id",
                Long.class, USER, COMMENTER)).containsExactly(comment.getId(), reply.getId());
    }

    @Test
    @DisplayName("없거나 삭제된 댓글, 숨긴 의견의 댓글은 MEME_COMMENT_NOT_FOUND이고 신고가 저장되지 않는다")
    void 댓글_없음() {
        for (Long id : new Long[] {deletedComment.getId(), commentOfHiddenOpinion.getId(), Long.MAX_VALUE}) {
            assertError(() -> memeAccuseService.accuseComment(command(id, USER)), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
        }
        assertThat(countAccuses()).isZero();
    }

    @Test
    @DisplayName("댓글 작성자는 자기 댓글을 신고할 수 없고, 같은 댓글을 다시 신고하면 ACCUSE_ALREADY_EXISTS")
    void 자기_댓글_중복() {
        assertError(() -> memeAccuseService.accuseComment(command(comment.getId(), COMMENTER)),
                AccuseErrorCode.ACCUSE_OWN_TARGET);

        memeAccuseService.accuseComment(command(comment.getId(), USER));
        assertError(() -> memeAccuseService.accuseComment(command(comment.getId(), USER)),
                AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("문서·의견·댓글의 id가 같아도 대상 종류가 달라서 각각 신고할 수 있다")
    void 대상_구분() {
        // H2 IDENTITY는 테이블마다 1부터 세서 첫 문서·의견·댓글의 id가 겹칠 수 있다. 겹쳐도 target으로 구분된다
        memeAccuseService.accuseInterpretation(command(opinion.getId(), USER));
        memeAccuseService.accuseComment(command(comment.getId(), USER));

        assertThat(countAccuses()).isEqualTo(2);
    }

    private long countAccuses() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class);
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}
