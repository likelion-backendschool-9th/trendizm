package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.VoteMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.event.MemeDeletedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeVoteType;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 내 의견 수정·삭제와 내 문서 삭제 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class MemeInterpretationDeleteServiceTest {

    private static final Long ME = 101L;
    private static final Long OTHER = 102L;
    private static final String SOURCE = "https://youtube.com/watch?v=delete01";

    @Autowired private MemeInterpretationService interpretationService;
    @Autowired private MemeCommentService commentService;
    @Autowired private MemeAccuseService accuseService;
    @Autowired private MemeModerationService moderationService;
    @Autowired private MemeAdminService adminService;
    @Autowired private MemeService memeService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationEvents events;

    private Long mine;
    private Long memeId;

    /** 내가 만든 문서와 내 의견 하나, 저장된 썸네일 */
    @BeforeEach
    void setUp() {
        LookupInterpretationsResponse created = write(ME, "내 뜻");
        mine = created.id();
        memeId = created.memeId();
        memeRepository.findById(memeId).orElseThrow().changeThumbnail("0123456789abcdef0123456789abcdef.jpg");
    }

    private LookupInterpretationsResponse write(Long userId, String meaning) {
        return interpretationService.createInterpretation(
                new CreateMemeInterpretationCommand("잘못쓴말", userId, meaning, "내용", SOURCE, userId + "의 제목"));
    }

    private void vote(Long userId, MemeVoteType type) {
        interpretationService.vote(new VoteMemeInterpretationCommand(mine, userId, type));
    }

    private void comment(Long userId) {
        commentService.createComment(new CreateMemeCommentCommand(mine, null, userId, "댓글"));
    }

    private MemeInterpretation opinion() {
        entityManager.flush();
        entityManager.clear();
        return interpretationRepository.findById(mine).orElseThrow();
    }

    private Meme meme() {
        entityManager.flush();
        entityManager.clear();
        return memeRepository.findById(memeId).orElseThrow();
    }

    private static void assertError(ThrowingCallable call, MemeErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    /** 의견 삭제와 문서 삭제가 모두 막히고, 아무것도 지워지지 않는다 */
    private void assertNotDeletable() {
        assertError(() -> interpretationService.deleteInterpretation(mine, ME), MemeErrorCode.MEME_INTERPRETATION_NOT_DELETABLE);
        assertError(() -> interpretationService.deleteMeme(memeId, ME), MemeErrorCode.MEME_NOT_DELETABLE);
        assertThat(opinion().isDeleted()).isFalse();
        assertThat(meme().isDeleted()).isFalse();
    }

    @Test
    @DisplayName("내 투표와 내 댓글만 있으면 의견을 지울 수 있다. 마지막 의견이라 문서도 함께 지우고 썸네일 파일을 지우게 한다. 글은 남는다")
    void 마지막_의견_삭제() {
        vote(ME, MemeVoteType.AGREE);
        comment(ME);

        interpretationService.deleteInterpretation(mine, ME);

        assertThat(opinion().isDeleted()).isTrue();
        assertThat(opinion().getContent()).isEqualTo("내용");
        assertThat(meme().isDeleted()).isTrue();
        assertThat(meme().getThumbnail()).isNull();
        assertThat(events.stream(MemeDeletedEvent.class))
                .containsExactly(new MemeDeletedEvent(memeId, "0123456789abcdef0123456789abcdef.jpg"));
        assertThat(memeService.getMemesByWord("잘못쓴말", null, null, 0, 10).content()).isEmpty();
        assertError(() -> interpretationService.getInterpretation(mine, ME), MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        assertError(() -> interpretationService.deleteInterpretation(mine, ME), MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
    }

    @Test
    @DisplayName("다른 사람의 동의가 있으면 의견도 문서도 지울 수 없다")
    void 남의_동의() {
        vote(OTHER, MemeVoteType.AGREE);
        assertNotDeletable();
    }

    @Test
    @DisplayName("다른 사람의 비동의가 있어도 지울 수 없고, 취소하면 지울 수 있다")
    void 남의_비동의() {
        vote(OTHER, MemeVoteType.DISAGREE);
        assertNotDeletable();

        interpretationService.cancelVote(mine, OTHER);
        interpretationService.deleteInterpretation(mine, ME);
        assertThat(opinion().isDeleted()).isTrue();
    }

    @Test
    @DisplayName("다른 사람의 댓글이 있으면 지울 수 없다")
    void 남의_댓글() {
        comment(OTHER);
        assertNotDeletable();
    }

    @Test
    @DisplayName("신고된 의견이나 신고된 문서의 마지막 의견은 지울 수 없다")
    void 신고() {
        accuseService.accuseInterpretation(new CreateMemeAccuseCommand(mine, OTHER, "hate", null));
        assertNotDeletable();
    }

    @Test
    @DisplayName("문서가 신고됐으면 마지막 의견을 지울 수 없다")
    void 문서_신고() {
        accuseService.accuseMeme(new CreateMemeAccuseCommand(memeId, OTHER, "hate", null));
        assertNotDeletable();
    }

    @Test
    @DisplayName("다른 사람의 의견이 있으면 내 의견만 지워지고 문서는 남는다. 문서는 지울 수 없다")
    void 남의_의견() {
        Long others = write(OTHER, "남의 뜻").id();

        assertError(() -> interpretationService.deleteMeme(memeId, ME), MemeErrorCode.MEME_NOT_DELETABLE);
        interpretationService.deleteInterpretation(mine, ME);

        assertThat(opinion().isDeleted()).isTrue();
        assertThat(meme().isDeleted()).isFalse();
        assertThat(interpretationService.getInterpretation(others, null).meaning()).isEqualTo("남의 뜻");
    }

    @Test
    @DisplayName("내가 만든 문서를 지우면 내 의견도 모두 지워진다")
    void 문서_삭제() {
        Long second = write(ME, "내 둘째 뜻").id();

        interpretationService.deleteMeme(memeId, ME);

        assertThat(meme().isDeleted()).isTrue();
        assertThat(opinion().isDeleted()).isTrue();
        assertThat(interpretationRepository.findById(second).orElseThrow().isDeleted()).isTrue();
    }

    @Test
    @DisplayName("다른 사람의 의견은 고치거나 지울 수 없고, 다른 사람이 만든 문서도 지울 수 없다")
    void 남의_것() {
        assertError(() -> interpretationService.updateInterpretation(
                new UpdateMemeInterpretationCommand(mine, OTHER, "뜻", "내용")), MemeErrorCode.MEME_INTERPRETATION_FORBIDDEN);
        assertError(() -> interpretationService.deleteInterpretation(mine, OTHER), MemeErrorCode.MEME_INTERPRETATION_FORBIDDEN);
        assertError(() -> interpretationService.deleteMeme(memeId, OTHER), MemeErrorCode.MEME_FORBIDDEN);
    }

    @Test
    @DisplayName("지운 문서의 단어·출처로 다시 쓰면 새로 쓴 사람의 문서로 되살아나고, 옛 의견은 나오지 않는다")
    void 되살리기() {
        interpretationService.deleteInterpretation(mine, ME);
        entityManager.flush();

        LookupInterpretationsResponse again = write(OTHER, "새 뜻");

        assertThat(again.memeId()).isEqualTo(memeId);
        assertThat(meme().isDeleted()).isFalse();
        assertThat(meme().isHidden()).isFalse();
        assertThat(meme().getUserId()).isEqualTo(OTHER);
        assertThat(meme().getTitle()).isEqualTo(OTHER + "의 제목");
        assertThat(opinion().isDeleted()).isTrue();
        assertThat(memeService.getMeme(memeId, OTHER).mine()).isTrue();
    }

    @Test
    @DisplayName("작성자가 지운 것은 관리자 목록·통계에서 빠지고, 관리자가 숨김 해제로 되살릴 수 없다")
    void 관리자() {
        interpretationService.deleteInterpretation(mine, ME);
        entityManager.flush();

        assertThat(adminService.getMemes("all", "잘못쓴말", 0, 10).content()).isEmpty();
        assertThat(adminService.getMemes("hidden", null, 0, 10).content()).isEmpty();
        assertThat(adminService.getStats().hidden()).isZero();
        assertError(() -> moderationService.changeMemeVisibility(memeId, false, null), MemeErrorCode.MEME_NOT_FOUND);
        assertError(() -> moderationService.changeInterpretationVisibility(mine, false, null),
                MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
    }

    @Test
    @DisplayName("다른 사람이 반응한 의견도 고칠 수 있고, 투표 수는 그대로다")
    void 수정() {
        vote(OTHER, MemeVoteType.AGREE);

        LookupInterpretationResponse edited = interpretationService.updateInterpretation(
                new UpdateMemeInterpretationCommand(mine, ME, "고친 뜻", "고친 내용"));

        assertThat(edited.meaning()).isEqualTo("고친 뜻");
        assertThat(edited.mine()).isTrue();
        assertThat(opinion().getContent()).isEqualTo("고친 내용");
        assertThat(opinion().getAgreeCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("관리자가 숨겼다가 풀기만 하면 수정 시각은 그대로다. 고치지 않은 의견에 (수정됨)이 붙지 않는다")
    void 숨김_해제_수정_시각() {
        LocalDateTime before = opinion().getUpdatedAt();

        moderationService.changeInterpretationVisibility(mine, true, "hate");
        assertThat(opinion().isHidden()).isTrue();
        moderationService.changeInterpretationVisibility(mine, false, null);

        assertThat(opinion().isHidden()).isFalse();
        assertThat(opinion().getUpdatedAt()).isEqualTo(before);
    }
}
