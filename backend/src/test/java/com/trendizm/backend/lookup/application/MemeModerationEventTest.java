package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.event.MemeContentModeratedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 숨김·삭제 때 작성자 알림용 MemeContentModeratedEvent */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class MemeModerationEventTest {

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
    private ApplicationEvents events;

    private Meme tmi;
    private MemeInterpretation opinion;
    private MemeComment reply;

    @BeforeEach
    void setUp() {
        tmi = memeRepository.save(Meme.create("TMI", CREATOR, "https://youtu.be/tmi01", null));
        opinion = interpretationRepository.save(MemeInterpretation.create(tmi.getId(), WRITER, "너무 많은 정보", "설명"));
        MemeComment comment = commentRepository.save(MemeComment.create(opinion.getId(), null, WRITER, "댓글"));
        reply = commentRepository.save(MemeComment.create(opinion.getId(), comment.getId(), COMMENTER, "대댓글"));
    }

    private List<MemeContentModeratedEvent> moderated() {
        return events.stream(MemeContentModeratedEvent.class).toList();
    }

    private static void assertError(ThrowingCallable call, MemeErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(code);
    }

    @Test
    @DisplayName("의견을 숨기면 작성자·문서·사유를 담아 한 번 발행한다. 이미 숨긴 의견을 다시 숨기거나 숨김을 풀 때는 발행하지 않는다")
    void 의견_숨김() {
        moderationService.changeInterpretationVisibility(opinion.getId(), true, " HATE ");
        moderationService.changeInterpretationVisibility(opinion.getId(), true, "ad");
        moderationService.changeInterpretationVisibility(opinion.getId(), false, null);

        assertThat(moderated()).containsExactly(new MemeContentModeratedEvent(
                MemeInterpretation.TABLE_NAME, opinion.getId(), WRITER, tmi.getId(), "hidden", "hate", "혐오·비하"));
    }

    @Test
    @DisplayName("문서를 숨기면 처음 만든 회원에게 보낼 이벤트를 발행한다. 숨김 해제는 사유 없이 되고 발행하지 않는다")
    void 문서_숨김() {
        moderationService.changeMemeVisibility(tmi.getId(), true, "false_info");
        moderationService.changeMemeVisibility(tmi.getId(), true, "false_info");
        moderationService.changeMemeVisibility(tmi.getId(), false, null);

        assertThat(moderated()).containsExactly(new MemeContentModeratedEvent(
                Meme.TABLE_NAME, tmi.getId(), CREATOR, tmi.getId(), "hidden", "false_info", "허위 정보"));
        assertThat(memeRepository.findById(tmi.getId())).get().extracting(Meme::isHidden).isEqualTo(false);
    }

    @Test
    @DisplayName("대댓글을 지우면 대댓글 작성자에게, 의견을 거쳐 찾은 문서 id를 담아 발행한다")
    void 댓글_삭제() {
        moderationService.deleteComment(reply.getId(), "sexual");

        assertThat(moderated()).containsExactly(new MemeContentModeratedEvent(
                MemeComment.TABLE_NAME, reply.getId(), COMMENTER, tmi.getId(), "deleted", "sexual", "선정적"));
    }

    @Test
    @DisplayName("작성자가 먼저 지운 댓글을 관리자가 지우면 남은 대기 신고만 닫고, 작성자 알림은 발행하지 않는다")
    void 작성자가_지운_댓글() {
        accuseService.accuseLookupMeme(
                new CreateAccuseCommand(MemeComment.TABLE_NAME, reply.getId(), COMMENTER, 999L, "hate", null));
        reply.markDeleted();

        moderationService.deleteComment(reply.getId(), "hate");

        assertThat(moderated()).isEmpty();
        assertThat(accuseService.getOpenAccuses(MemeComment.TABLE_NAME, reply.getId())).isEmpty();
        assertThat(accuseService.getClosedAccuses(MemeComment.TABLE_NAME, reply.getId()))
                .extracting(AccuseDetailResponse::closeAction).containsExactly("deleted");
        assertError(() -> moderationService.deleteComment(reply.getId(), "hate"), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("숨기거나 지울 때 사유가 없거나 목록에 없으면 MEME_INVALID_MODERATION_REASON이고 아무것도 바뀌지 않는다")
    void 잘못된_사유() {
        for (String reason : new String[] {null, "", "spam"}) {
            assertError(() -> moderationService.changeInterpretationVisibility(opinion.getId(), true, reason),
                    MemeErrorCode.MEME_INVALID_MODERATION_REASON);
            assertError(() -> moderationService.changeMemeVisibility(tmi.getId(), true, reason),
                    MemeErrorCode.MEME_INVALID_MODERATION_REASON);
            assertError(() -> moderationService.deleteComment(reply.getId(), reason),
                    MemeErrorCode.MEME_INVALID_MODERATION_REASON);
        }

        assertThat(moderated()).isEmpty();
        assertThat(opinion.isHidden()).isFalse();
        assertThat(tmi.isHidden()).isFalse();
        assertThat(reply.isDeleted()).isFalse();
    }
}
