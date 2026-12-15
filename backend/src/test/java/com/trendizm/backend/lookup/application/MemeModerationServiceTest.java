package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.lookup.application.dto.LookupMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.VoteMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationSort;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeVoteType;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@RecordApplicationEvents
class MemeModerationServiceTest {

    private static final Long WRITER = 2L;
    private static final Long COMMENTER = 3L;
    private static final Long REPORTER = 7L;
    private static final Long OTHER_REPORTER = 8L;

    @Autowired
    private MemeModerationService moderationService;

    @Autowired
    private MemeAccuseService accuseService;

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeCommentService commentService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private MemeCommentRepository commentRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEvents events;

    private Meme tmi;
    private MemeInterpretation opinion;
    private MemeInterpretation other;
    private MemeComment comment;
    private MemeComment otherComment;

    /** 공개 문서 TMI의 의견 두 개와, 첫 의견의 댓글 두 개. 테스트가 끝나면 롤백된다 */
    @BeforeEach
    void setUp() {
        tmi = memeRepository.save(Meme.create("TMI", 1L, "https://youtu.be/tmi01", null));
        opinion = interpretationRepository.save(MemeInterpretation.create(tmi.getId(), WRITER, "너무 많은 정보", "내용"));
        other = interpretationRepository.save(MemeInterpretation.create(tmi.getId(), WRITER, "다른 의견", "내용"));
        comment = commentRepository.save(MemeComment.create(opinion.getId(), null, COMMENTER, "댓글"));
        otherComment = commentRepository.save(MemeComment.create(opinion.getId(), null, COMMENTER, "다른 댓글"));
    }

    private static CreateMemeAccuseCommand accuse(Long targetId, Long userId) {
        return new CreateMemeAccuseCommand(targetId, userId, "hate", null);
    }

    /** target·target_id의 처리 대기 신고 수 */
    private long openAccuses(String target, Long targetId) {
        entityManager.flush();
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = ? AND target_id = ? AND closed_at IS NULL",
                Long.class, target, targetId);
    }

    @Test
    @DisplayName("관리자가 댓글을 지우면 삭제 표시만 하고(행은 남김) 좋아요를 정리하며, 그 댓글의 대기 신고만 닫는다")
    void 댓글_삭제() {
        commentService.likeComment(comment.getId(), REPORTER);
        accuseService.accuseComment(accuse(comment.getId(), REPORTER));
        accuseService.accuseComment(accuse(comment.getId(), OTHER_REPORTER));
        accuseService.accuseComment(accuse(otherComment.getId(), REPORTER));

        moderationService.deleteComment(comment.getId(), "hate");

        entityManager.flush();
        entityManager.clear();
        assertThat(commentRepository.findById(comment.getId())).get().satisfies(found ->
                assertThat(found.isDeleted()).isTrue());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM meme_comment_likes WHERE comment_id = ?", Long.class, comment.getId())).isZero();
        assertThat(openAccuses(MemeComment.TABLE_NAME, comment.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = 'meme_comments' AND target_id = ?",
                Long.class, comment.getId())).isEqualTo(2);
        assertThat(openAccuses(MemeComment.TABLE_NAME, otherComment.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("없거나 이미 삭제된 댓글을 지우면 MEME_COMMENT_NOT_FOUND")
    void 댓글_삭제_없음() {
        moderationService.deleteComment(comment.getId(), "hate");

        assertError(() -> moderationService.deleteComment(comment.getId(), "hate"), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
        assertError(() -> moderationService.deleteComment(Long.MAX_VALUE, "hate"), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("의견을 숨기면 그 의견의 대기 신고를 닫고, 목록·단건 조회·투표·댓글에서 없는 의견이 된다")
    void 의견_숨김() {
        accuseService.accuseInterpretation(accuse(opinion.getId(), REPORTER));
        accuseService.accuseInterpretation(accuse(other.getId(), REPORTER));

        moderationService.changeInterpretationVisibility(opinion.getId(), true, "hate");
        entityManager.flush();
        entityManager.clear();

        assertThat(openAccuses(MemeInterpretation.TABLE_NAME, opinion.getId())).isZero();
        assertThat(openAccuses(MemeInterpretation.TABLE_NAME, other.getId())).isEqualTo(1);
        assertThat(interpretationService.getInterpretations(tmi.getId(), null, MemeInterpretationSort.TRUST, 0, 10).content())
                .extracting(LookupMemeInterpretationsResponse::id).containsExactly(other.getId());
        assertError(() -> interpretationService.getInterpretation(opinion.getId(), null),
                MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        assertError(() -> interpretationService.vote(
                        new VoteMemeInterpretationCommand(opinion.getId(), REPORTER, MemeVoteType.AGREE)),
                MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        assertError(() -> commentService.getComments(opinion.getId(), null, 0, 10),
                MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        assertError(() -> commentService.createComment(
                        new CreateMemeCommentCommand(opinion.getId(), null, REPORTER, "댓글")),
                MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        assertError(() -> commentService.likeComment(comment.getId(), REPORTER), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("숨김을 풀면 다시 보이고, 상태가 실제로 바뀔 때만 MemeOpinionsChangedEvent를 낸다")
    void 의견_숨김_해제() {
        moderationService.changeInterpretationVisibility(opinion.getId(), true, "hate");
        moderationService.changeInterpretationVisibility(opinion.getId(), true, "hate");
        moderationService.changeInterpretationVisibility(opinion.getId(), false, null);
        moderationService.changeInterpretationVisibility(opinion.getId(), false, null);
        entityManager.flush();
        entityManager.clear();

        assertThat(interpretationService.getInterpretation(opinion.getId(), null).id()).isEqualTo(opinion.getId());
        assertThat(events.stream(MemeOpinionsChangedEvent.class))
                .containsExactly(new MemeOpinionsChangedEvent(tmi.getId()), new MemeOpinionsChangedEvent(tmi.getId()));
    }

    @Test
    @DisplayName("숨긴 문서의 의견도 관리자는 숨길 수 있고, 없는 의견이면 MEME_INTERPRETATION_NOT_FOUND")
    void 의견_숨김_대상() {
        tmi.hide();

        moderationService.changeInterpretationVisibility(opinion.getId(), true, "hate");

        assertThat(interpretationRepository.findById(opinion.getId())).get()
                .satisfies(found -> assertThat(found.isHidden()).isTrue());
        assertError(() -> moderationService.changeInterpretationVisibility(Long.MAX_VALUE, true, "hate"),
                MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
    }

    @Test
    @DisplayName("status 칼럼을 비워 넣은 기존 의견 행은 DB 기본값으로 PUBLIC이 된다")
    void 상태_기본값() {
        jdbcTemplate.update("INSERT INTO meme_interpretations (meme_id, user_id, meaning, content, agree_count, "
                + "disagree_count, created_at, updated_at) VALUES (?, ?, '뜻', '내용', 0, 0, CURRENT_TIMESTAMP, "
                + "CURRENT_TIMESTAMP)", tmi.getId(), WRITER);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM meme_interpretations WHERE meaning = '뜻'", String.class)).isEqualTo("PUBLIC");
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}
