package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.ItemsCommentResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.UpdateItemCommentCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.ItemCommentSort;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 아이템 댓글 수정·삭제 */
@SpringBootTest
@Transactional
class ItemCommentEditServiceTest {

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemAccuseService itemAccuseService;

    @Autowired
    private MemberService memberService;

    private Long asker;
    private Long writer;
    private Long other;
    private Long questionId;

    @BeforeEach
    void setUp() {
        asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "작성자", false));
        other = memberService.register(new RegisterMemberCommand("other@test.com", "encoded", "다른사람", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
    }

    private Long comment(Long parentId, Long userId, String content) {
        return itemService.createComment(new CreateItemCommentCommand(questionId, parentId, userId, content)).id();
    }

    private List<ItemCommentsResponse> comments(Long viewerId, ItemCommentSort sort) {
        return itemService.getComments(questionId, viewerId, sort, 0, 10).content();
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("내 댓글은 내용을 고칠 수 있고, 목록에도 고친 내용이 나온다")
    void 댓글_수정() {
        Long commentId = comment(null, writer, "처음 내용");

        ItemsCommentResponse updated = itemService.updateComment(new UpdateItemCommentCommand(commentId, writer, "고친 내용"));

        assertThat(updated.content()).isEqualTo("고친 내용");
        assertThat(updated.mine()).isTrue();
        assertThat(updated.updatedAt()).isNotNull();
        assertThat(comments(writer, ItemCommentSort.LATEST)).singleElement()
                .satisfies(found -> assertThat(found.content()).isEqualTo("고친 내용"));
    }

    @Test
    @DisplayName("다른 사람의 댓글은 고치거나 지울 수 없다 (ITEM_COMMENT_FORBIDDEN)")
    void 다른_사람_댓글() {
        Long commentId = comment(null, writer, "내용");

        assertError(() -> itemService.updateComment(new UpdateItemCommentCommand(commentId, other, "바꿈")),
                ItemErrorCode.ITEM_COMMENT_FORBIDDEN);
        assertError(() -> itemService.deleteComment(commentId, other), ItemErrorCode.ITEM_COMMENT_FORBIDDEN);
        assertThat(comments(null, ItemCommentSort.LATEST)).singleElement()
                .satisfies(found -> assertThat(found.content()).isEqualTo("내용"));
    }

    @Test
    @DisplayName("대댓글이 없는 댓글을 지우면 목록과 댓글 수에서 빠진다")
    void 댓글_삭제() {
        Long keep = comment(null, other, "남는 댓글");
        Long commentId = comment(null, writer, "지울 댓글");

        itemService.deleteComment(commentId, writer);

        assertThat(comments(null, ItemCommentSort.LATEST)).extracting(ItemCommentsResponse::id).containsExactly(keep);
        assertThat(comments(null, ItemCommentSort.LIKES)).extracting(ItemCommentsResponse::id).containsExactly(keep);
        assertThat(itemService.getQuestion(questionId, null).commentCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("대댓글이 남은 댓글을 지우면 내용·작성자 없이 \"삭제된 댓글\"로 남고, 지운 대댓글은 빠진다")
    void 대댓글_있는_댓글_삭제() {
        Long parentId = comment(null, writer, "부모");
        comment(parentId, other, "남는 답글");
        Long deletedReply = comment(parentId, writer, "지울 답글");
        itemService.likeComment(parentId, other);

        itemService.deleteComment(deletedReply, writer);
        itemService.deleteComment(parentId, writer);

        assertThat(comments(writer, ItemCommentSort.LATEST)).singleElement().satisfies(parent -> {
            assertThat(parent.deleted()).isTrue();
            assertThat(parent.content()).isNull();
            assertThat(parent.authorNickname()).isNull();
            assertThat(parent.likeCount()).isZero();
            assertThat(parent.mine()).isFalse();
            assertThat(parent.replies()).extracting(ItemCommentsResponse::content).containsExactly("남는 답글");
        });
        assertThat(itemService.getQuestion(questionId, null).commentCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("지운 댓글은 다시 고치거나 지우거나, 공감·답글·신고할 수 없다")
    void 지운_댓글() {
        Long commentId = comment(null, writer, "내용");
        itemService.deleteComment(commentId, writer);

        assertError(() -> itemService.updateComment(new UpdateItemCommentCommand(commentId, writer, "바꿈")),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemService.deleteComment(commentId, writer), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemService.likeComment(commentId, other), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> comment(commentId, other, "답글"), ItemErrorCode.ITEM_INVALID_PARENT_COMMENT);
        assertError(() -> itemAccuseService.accuseComment(new CreateItemAccuseCommand(commentId, other, "ad", null)),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("숨긴 질문 글의 댓글은 고치거나 지울 수 없다 (ITEM_COMMENT_NOT_FOUND)")
    void 숨긴_질문_글() {
        Long commentId = comment(null, writer, "내용");
        itemService.changeQuestionVisibility(questionId, false);

        assertError(() -> itemService.updateComment(new UpdateItemCommentCommand(commentId, writer, "바꿈")),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemService.deleteComment(commentId, writer), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
    }
}
