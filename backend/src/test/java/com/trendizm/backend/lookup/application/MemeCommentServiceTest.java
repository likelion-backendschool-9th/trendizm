package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupCommentResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationCommentsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeCommentCommand;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentLikeRepository;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class MemeCommentServiceTest {

    @Autowired
    private MemeCommentService commentService;

    @Autowired
    private MemeAccuseService accuseService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private MemeCommentRepository commentRepository;

    @Autowired
    private MemeCommentLikeRepository commentLikeRepository;

    @Autowired
    private MemberService memberService;

    private Long writer;
    private Long reader;
    private Long interpretationId;
    private Long otherInterpretationId;
    private Long hiddenInterpretationId;

    /** 회원 2명, 공개 문서의 의견 2개, 숨김 문서의 의견 1개. 테스트가 끝나면 롤백된다 */
    @BeforeEach
    void setUp() {
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "밈장인", false));
        reader = memberService.register(new RegisterMemberCommand("reader@test.com", "encoded", "TMI러", false));
        Long memeId = memeRepository.save(Meme.create("TMI", writer, "https://youtu.be/tmi01", null)).getId();
        interpretationId = interpretationRepository.save(
                MemeInterpretation.create(memeId, writer, "Too Much Information", "내용")).getId();
        otherInterpretationId = interpretationRepository.save(
                MemeInterpretation.create(memeId, writer, "다른 뜻", "내용")).getId();

        Meme hidden = Meme.create("알숨김", writer, "https://example.com/hidden", null);
        hidden.hide();
        Long hiddenMemeId = memeRepository.save(hidden).getId();
        hiddenInterpretationId = interpretationRepository.save(
                MemeInterpretation.create(hiddenMemeId, writer, "숨김 의견", "내용")).getId();
    }

    private LookupInterpretationCommentsResponse comment(Long userId, String content) {
        return commentService.createComment(new CreateMemeCommentCommand(interpretationId, null, userId, content));
    }

    private LookupInterpretationCommentsResponse reply(Long parentId, Long userId, String content) {
        return commentService.createComment(new CreateMemeCommentCommand(interpretationId, parentId, userId, content));
    }

    private List<LookupInterpretationCommentsResponse> comments(Long viewerId) {
        return commentService.getComments(interpretationId, viewerId, 0, 20).content();
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }

    @Test
    @DisplayName("보는 사람 기준으로 내 댓글(mine)과 이미 신고한 댓글(accusedByMe)을 알려 준다. 대댓글도 같고, 비로그인이면 모두 false")
    void 내_댓글과_신고한_댓글() {
        LookupInterpretationCommentsResponse mine = comment(reader, "내 댓글");
        LookupInterpretationCommentsResponse others = comment(writer, "남의 댓글");
        LookupInterpretationCommentsResponse reply = reply(mine.id(), writer, "남의 대댓글");
        accuseService.accuseComment(new CreateMemeAccuseCommand(others.id(), reader, "hate", null));
        accuseService.accuseComment(new CreateMemeAccuseCommand(reply.id(), reader, "hate", null));

        assertThat(mine.mine()).isTrue();
        assertThat(comments(reader)).extracting(LookupInterpretationCommentsResponse::mine).containsExactly(false, true);
        assertThat(comments(reader)).extracting(LookupInterpretationCommentsResponse::accusedByMe).containsExactly(true, false);
        assertThat(comments(reader).get(1).replies().get(0).accusedByMe()).isTrue();
        assertThat(comments(writer)).noneMatch(LookupInterpretationCommentsResponse::accusedByMe);
        assertThat(comments(null)).noneMatch(comment -> comment.mine() || comment.accusedByMe());
    }

    @Test
    @DisplayName("댓글은 최신순, 대댓글은 댓글마다 오래된 순으로 담고 작성자 닉네임을 붙인다")
    void 댓글_목록() {
        LookupInterpretationCommentsResponse first = comment(writer, "첫 댓글");
        LookupInterpretationCommentsResponse second = comment(reader, "둘째 댓글");
        LookupInterpretationCommentsResponse olderReply = reply(first.id(), reader, "먼저 단 답글");
        LookupInterpretationCommentsResponse newerReply = reply(first.id(), writer, "나중 단 답글");

        List<LookupInterpretationCommentsResponse> list = comments(null);

        assertThat(list).extracting(LookupInterpretationCommentsResponse::id).containsExactly(second.id(), first.id());
        assertThat(list.get(0).authorNickname()).isEqualTo("TMI러");
        assertThat(list.get(1).replies()).extracting(LookupInterpretationCommentsResponse::id)
                .containsExactly(olderReply.id(), newerReply.id());
        assertThat(list.get(1).replies().get(0).parentId()).isEqualTo(first.id());
    }

    @Test
    @DisplayName("페이지는 댓글(대댓글 제외) 기준으로 나눈다")
    void 댓글_페이지() {
        LookupInterpretationCommentsResponse first = comment(writer, "1");
        comment(writer, "2");
        comment(writer, "3");
        reply(first.id(), reader, "답글");

        PageResponse<LookupInterpretationCommentsResponse> page = commentService.getComments(interpretationId, null, 1, 2);

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).extracting(LookupInterpretationCommentsResponse::id).containsExactly(first.id());
        assertThat(page.content().get(0).replies()).hasSize(1);
    }

    @Test
    @DisplayName("이어 받기: 그사이 앞쪽 댓글이나 마지막으로 받은 댓글이 지워져도 다음 댓글을 건너뛰지 않고, 전체 수는 남은 댓글이 아닌 전체 기준이다")
    void 댓글_이어_받기() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(comment(writer, "댓글 " + i).id());
        }
        reply(ids.get(2), reader, "답글");
        assertThat(commentService.getComments(interpretationId, null, 0, 2).content())
                .extracting(LookupInterpretationCommentsResponse::id).containsExactly(ids.get(4), ids.get(3));

        commentService.deleteComment(ids.get(4), writer);
        commentService.deleteComment(ids.get(3), writer);
        PageResponse<LookupInterpretationCommentsResponse> next = commentService.getCommentsBefore(interpretationId, null, ids.get(3), 2);

        assertThat(next.content()).extracting(LookupInterpretationCommentsResponse::id).containsExactly(ids.get(2), ids.get(1));
        assertThat(next.content().get(0).replies()).hasSize(1);
        assertThat(next.hasNext()).isTrue();
        assertThat(next.totalElements()).isEqualTo(3);

        PageResponse<LookupInterpretationCommentsResponse> last = commentService.getCommentsBefore(interpretationId, null, ids.get(1), 2);
        assertThat(last.content()).extracting(LookupInterpretationCommentsResponse::id).containsExactly(ids.get(0));
        assertThat(last.hasNext()).isFalse();
        assertThat(commentService.getCommentsBefore(otherInterpretationId, null, ids.get(4), 2).content()).isEmpty();
    }

    @Test
    @DisplayName("대댓글은 같은 의견의 댓글에만 달 수 있고, 대댓글·다른 의견의 댓글·없는 댓글이면 MEME_INVALID_PARENT_COMMENT")
    void 잘못된_부모_댓글() {
        LookupInterpretationCommentsResponse parent = comment(writer, "댓글");
        LookupInterpretationCommentsResponse child = reply(parent.id(), reader, "답글");
        LookupInterpretationCommentsResponse other = commentService.createComment(
                new CreateMemeCommentCommand(otherInterpretationId, null, writer, "다른 의견 댓글"));

        for (Long parentId : List.of(child.id(), other.id(), -1L)) {
            assertError(() -> reply(parentId, reader, "답글"), MemeErrorCode.MEME_INVALID_PARENT_COMMENT);
        }
    }

    @Test
    @DisplayName("없는 의견이나 숨김 문서의 의견에는 댓글을 보거나 쓸 수 없다 (MEME_INTERPRETATION_NOT_FOUND)")
    void 의견_없음() {
        for (Long id : List.of(-1L, hiddenInterpretationId)) {
            assertError(() -> commentService.getComments(id, null, 0, 20), MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
            assertError(() -> commentService.createComment(new CreateMemeCommentCommand(id, null, writer, "댓글")),
                    MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("좋아요는 한 사람이 한 번만 세고, 로그인한 사람에게만 likedByMe가 나오고, 취소하면 빠진다")
    void 좋아요() {
        LookupInterpretationCommentsResponse target = comment(writer, "댓글");

        commentService.likeComment(target.id(), reader);
        commentService.likeComment(target.id(), reader);
        commentService.likeComment(target.id(), writer);

        assertThat(comments(reader).get(0).likeCount()).isEqualTo(2);
        assertThat(comments(reader).get(0).likedByMe()).isTrue();
        assertThat(comments(null).get(0).likedByMe()).isFalse();

        commentService.unlikeComment(target.id(), reader);
        commentService.unlikeComment(target.id(), reader);

        assertThat(comments(reader).get(0).likeCount()).isEqualTo(1);
        assertThat(comments(reader).get(0).likedByMe()).isFalse();
    }

    @Test
    @DisplayName("작성자는 댓글을 고칠 수 있고, 남의 댓글이면 MEME_COMMENT_FORBIDDEN, 없는 댓글이면 MEME_COMMENT_NOT_FOUND")
    void 댓글_수정() {
        LookupInterpretationCommentsResponse target = comment(writer, "처음 내용");

        LookupCommentResponse updated = commentService.updateComment(
                new UpdateMemeCommentCommand(target.id(), writer, "고친 내용"));

        assertThat(updated.content()).isEqualTo("고친 내용");
        assertThat(updated.updatedAt()).isAfterOrEqualTo(target.updatedAt());
        assertThat(comments(null).get(0).content()).isEqualTo("고친 내용");
        assertError(() -> commentService.updateComment(new UpdateMemeCommentCommand(target.id(), reader, "남의 수정")),
                MemeErrorCode.MEME_COMMENT_FORBIDDEN);
        assertError(() -> commentService.updateComment(new UpdateMemeCommentCommand(-1L, writer, "없는 댓글")),
                MemeErrorCode.MEME_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("댓글을 지우면 행은 남고(논리 삭제) 좋아요는 지워진다. 대댓글이 없으면 목록에서 빠지고, 남의 댓글은 지울 수 없다")
    void 댓글_삭제() {
        LookupInterpretationCommentsResponse target = comment(writer, "댓글");
        commentService.likeComment(target.id(), reader);

        assertError(() -> commentService.deleteComment(target.id(), reader), MemeErrorCode.MEME_COMMENT_FORBIDDEN);
        commentService.deleteComment(target.id(), writer);

        assertThat(comments(null)).isEmpty();
        assertThat(commentRepository.findById(target.id())).hasValueSatisfying(saved -> {
            assertThat(saved.isDeleted()).isTrue();
            assertThat(saved.getContent()).isEqualTo("댓글");
        });
        assertThat(commentLikeRepository.countGroupByCommentId(List.of(target.id()))).isEmpty();
    }

    @Test
    @DisplayName("대댓글이 있는 댓글을 지우면 '삭제된 댓글'로 남고 대댓글은 그대로다. 그 댓글은 수정·좋아요·답글·삭제가 안 된다")
    void 대댓글_있는_댓글_삭제() {
        LookupInterpretationCommentsResponse parent = comment(writer, "지울 댓글");
        LookupInterpretationCommentsResponse child = reply(parent.id(), reader, "남의 답글");
        commentService.likeComment(parent.id(), reader);

        commentService.deleteComment(parent.id(), writer);

        LookupInterpretationCommentsResponse shown = comments(reader).get(0);
        assertThat(shown.deleted()).isTrue();
        assertThat(shown.content()).isNull();
        assertThat(shown.userId()).isNull();
        assertThat(shown.authorNickname()).isNull();
        assertThat(shown.likeCount()).isZero();
        assertThat(shown.replies()).extracting(LookupInterpretationCommentsResponse::id).containsExactly(child.id());

        assertError(() -> commentService.updateComment(new UpdateMemeCommentCommand(parent.id(), writer, "부활")),
                MemeErrorCode.MEME_COMMENT_NOT_FOUND);
        assertError(() -> commentService.likeComment(parent.id(), reader), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
        assertError(() -> commentService.deleteComment(parent.id(), writer), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
        assertError(() -> reply(parent.id(), reader, "또 답글"), MemeErrorCode.MEME_INVALID_PARENT_COMMENT);
    }

    @Test
    @DisplayName("삭제된 댓글은 살아 있는 대댓글이 없어지면 목록에서 빠지지만, 댓글·대댓글 행은 모두 남는다")
    void 마지막_대댓글_삭제() {
        LookupInterpretationCommentsResponse parent = comment(writer, "지울 댓글");
        LookupInterpretationCommentsResponse first = reply(parent.id(), reader, "답글 1");
        LookupInterpretationCommentsResponse second = reply(parent.id(), writer, "답글 2");
        commentService.deleteComment(parent.id(), writer);

        commentService.deleteComment(first.id(), reader);
        assertThat(comments(null)).singleElement().satisfies(shown -> {
            assertThat(shown.deleted()).isTrue();
            assertThat(shown.replies()).extracting(LookupInterpretationCommentsResponse::id).containsExactly(second.id());
        });

        commentService.deleteComment(second.id(), writer);
        assertThat(comments(null)).isEmpty();
        assertThat(commentService.getComments(interpretationId, null, 0, 20).totalElements()).isZero();
        for (Long id : List.of(parent.id(), first.id(), second.id())) {
            assertThat(commentRepository.findById(id)).hasValueSatisfying(saved -> assertThat(saved.isDeleted()).isTrue());
        }
    }

    @Test
    @DisplayName("삭제되지 않은 댓글의 대댓글을 지우면 대댓글만 목록에서 빠지고 행은 남는다")
    void 대댓글_삭제() {
        LookupInterpretationCommentsResponse parent = comment(writer, "댓글");
        LookupInterpretationCommentsResponse child = reply(parent.id(), reader, "답글");

        commentService.deleteComment(child.id(), reader);

        assertThat(comments(null)).singleElement().satisfies(shown -> {
            assertThat(shown.deleted()).isFalse();
            assertThat(shown.replies()).isEmpty();
        });
        assertThat(commentRepository.findById(child.id())).hasValueSatisfying(saved -> assertThat(saved.isDeleted()).isTrue());
        assertError(() -> commentService.deleteComment(child.id(), reader), MemeErrorCode.MEME_COMMENT_NOT_FOUND);
    }
}
