package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.event.ItemCommentAddedEvent;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.ItemCommentSort;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.port.PointService;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * 추천 아이템 댓글. 쓰는 사람·보는 사람·알림 받는 사람이 그 아이템을 열람했거나 등록했는지에 따라 갈린다.
 * 알림 리스너는 질문 작성자 칸에 새 댓글 알림, 부모 작성자 칸에 답글 알림을 만들고, 두 칸이 같은 사람이면 답글 알림만 보낸다.
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class ItemRecommendationCommentServiceTest {

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemAccuseService itemAccuseService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private PointService pointService;

    @Autowired
    private ApplicationEvents events;

    private Long asker;
    private Long owner;
    private Long viewer;
    private Long outsider;
    private Long questionId;
    private Long itemId;

    @BeforeEach
    void setUp() {
        asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        owner = memberService.register(new RegisterMemberCommand("owner@test.com", "encoded", "등록자", false));
        viewer = memberService.register(new RegisterMemberCommand("viewer@test.com", "encoded", "열람자", false));
        outsider = memberService.register(new RegisterMemberCommand("outsider@test.com", "encoded", "구경꾼", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        itemId = itemService.createRecommendation(new CreateItemCommand(questionId, owner, "포근 양말", "무신사",
                12000, List.of("화이트"), "정말 따뜻해요", null, null, List.of(ItemAdDisclosure.NONE))).id();
        pointService.rewardForReview(viewer, 1L, 300);
        itemService.unlockRecommendation(itemId, viewer);
    }

    @Test
    @DisplayName("아이템 댓글은 열람자와 등록자만 쓸 수 있다. 안 연 회원은 403, 다른 글·없는 아이템·숨긴 아이템은 거절된다")
    void 아이템_댓글_쓰기() {
        assertThat(ItemErrorCode.ITEM_COMMENT_ITEM_LOCKED.status()).isEqualTo(HttpStatus.FORBIDDEN);

        ItemCommentsResponse byViewer = comment(questionId, null, viewer, itemId, "열어 봤어요");
        ItemCommentsResponse byOwner = comment(questionId, null, owner, itemId, "제가 올렸어요");
        assertThat(byViewer.itemId()).isEqualTo(itemId);
        assertThat(byViewer.itemTitle()).isEqualTo("포근 양말");
        assertThat(byOwner.itemId()).isEqualTo(itemId);
        assertThat(byOwner.itemTitle()).isEqualTo("포근 양말");

        assertError(() -> comment(questionId, null, outsider, itemId, "안 열었어요"),
                ItemErrorCode.ITEM_COMMENT_ITEM_LOCKED);
        assertError(() -> comment(questionId, null, viewer, 999_999L, "없는 아이템"),
                ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);

        Long otherQuestion = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.SHOES, "다른 질문", "다른 내용")).id();
        Long otherItem = itemService.createRecommendation(new CreateItemCommand(otherQuestion, owner, "다른 양말", null,
                null, List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        assertError(() -> comment(questionId, null, viewer, otherItem, "다른 글의 아이템"),
                ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);

        itemService.changeRecommendationVisibility(itemId, false);
        assertError(() -> comment(questionId, null, viewer, itemId, "숨긴 뒤"),
                ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
        assertError(() -> comment(questionId, null, owner, itemId, "등록자도 숨긴 뒤"),
                ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
    }

    @Test
    @DisplayName("대댓글의 아이템은 요청 값과 상관없이 부모 댓글을 따른다. 그 아이템을 안 연 회원은 403이다")
    void 대댓글은_부모_아이템을_따른다() {
        Long parent = comment(questionId, null, owner, itemId, "부모").id();
        Long otherItem = itemService.createRecommendation(new CreateItemCommand(questionId, owner, "다른 양말", null,
                null, List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();

        ItemCommentsResponse reply = comment(questionId, parent, viewer, otherItem, "답글");
        assertThat(reply.parentId()).isEqualTo(parent);
        assertThat(reply.itemId()).isEqualTo(itemId);
        assertThat(reply.itemTitle()).isEqualTo("포근 양말");

        assertError(() -> comment(questionId, parent, outsider, null, "안 연 답글"),
                ItemErrorCode.ITEM_COMMENT_ITEM_LOCKED);

        Long plain = comment(questionId, null, asker, null, "질문 댓글").id();
        ItemCommentsResponse plainReply = comment(questionId, plain, outsider, itemId, "질문 댓글의 답글");
        assertThat(plainReply.itemId()).isNull();
        assertThat(plainReply.itemTitle()).isNull();
    }

    @Test
    @DisplayName("댓글 목록과 댓글 수는 보는 사람마다 다르다. 비로그인·안 연 회원은 아이템 댓글이 빠지고, 열람자·등록자는 본다")
    void 보는_사람마다_목록과_댓글_수() {
        Long otherQuestion = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.SHOES, "다른 질문", "다른 내용")).id();
        comment(questionId, null, asker, null, "질문 댓글");
        Long itemComment = comment(questionId, null, owner, itemId, "아이템 댓글").id();
        comment(questionId, itemComment, viewer, null, "아이템 답글");
        comment(otherQuestion, null, asker, null, "다른 글 댓글");

        assertThat(listCounts(null)).containsEntry(questionId, 1L).containsEntry(otherQuestion, 1L);
        assertThat(listCounts(outsider)).containsEntry(questionId, 1L).containsEntry(otherQuestion, 1L);
        assertThat(listCounts(viewer)).containsEntry(questionId, 3L).containsEntry(otherQuestion, 1L);
        assertThat(listCounts(owner)).containsEntry(questionId, 3L).containsEntry(otherQuestion, 1L);

        assertThat(itemService.getQuestion(questionId, null).commentCount()).isEqualTo(1);
        assertThat(itemService.getQuestion(questionId, outsider).commentCount()).isEqualTo(1);
        assertThat(itemService.getQuestion(questionId, viewer).commentCount()).isEqualTo(3);
        assertThat(itemService.getQuestion(questionId, owner).commentCount()).isEqualTo(3);

        // 저장한 콘텐츠 목록(다른 도메인이 id로 부르는 목록)도 같은 기준으로 센다
        assertThat(itemService.getPublicQuestions(List.of(questionId), null).get(0).commentCount()).isEqualTo(1);
        assertThat(itemService.getPublicQuestions(List.of(questionId), outsider).get(0).commentCount()).isEqualTo(1);
        assertThat(itemService.getPublicQuestions(List.of(questionId), viewer).get(0).commentCount()).isEqualTo(3);

        assertThat(visibleIds(null)).containsExactly(commentIdOf("질문 댓글", null));
        assertThat(visibleIds(outsider)).containsExactly(commentIdOf("질문 댓글", outsider));
        assertThat(visibleIds(viewer)).containsExactly(itemComment, commentIdOf("질문 댓글", viewer));
        ItemCommentsResponse opened = itemService.getComments(questionId, viewer, 0, 20).content().get(0);
        assertThat(opened.itemTitle()).isEqualTo("포근 양말");
        assertThat(opened.replies()).singleElement().extracting(ItemCommentsResponse::itemId, ItemCommentsResponse::itemTitle)
                .containsExactly(itemId, "포근 양말");
        assertThat(itemService.getComments(questionId, outsider, ItemCommentSort.LIKES, 0, 20).content())
                .extracting(ItemCommentsResponse::itemId).containsOnlyNulls();
    }

    @Test
    @DisplayName("숨긴 아이템의 댓글은 열람자와 등록자를 포함한 모두에게 목록과 댓글 수에서 빠진다")
    void 숨긴_아이템_댓글은_안_보인다() {
        comment(questionId, null, asker, null, "질문 댓글");
        Long itemComment = comment(questionId, null, viewer, itemId, "아이템 댓글").id();
        comment(questionId, itemComment, owner, null, "아이템 답글");

        itemService.changeRecommendationVisibility(itemId, false);

        assertThat(listCounts(viewer)).containsEntry(questionId, 1L);
        assertThat(listCounts(owner)).containsEntry(questionId, 1L);
        assertThat(listCounts(null)).containsEntry(questionId, 1L);
        assertThat(itemService.getQuestion(questionId, viewer).commentCount()).isEqualTo(1);
        assertThat(visibleIds(viewer)).doesNotContain(itemComment);
        assertThat(visibleIds(owner)).doesNotContain(itemComment);
        assertThat(itemService.getComments(questionId, viewer, ItemCommentSort.LIKES, 0, 20).content())
                .extracting(ItemCommentsResponse::id).doesNotContain(itemComment);
    }

    @Test
    @DisplayName("목록에 안 보이는 아이템 댓글은 id로 보내도 공감·신고·작성자 차단이 안 된다(404). 열람자·등록자는 된다")
    void 안_보이는_아이템_댓글은_공감_신고_차단_불가() {
        Long itemComment = comment(questionId, null, viewer, itemId, "아이템 댓글").id();

        assertError(() -> itemService.likeComment(itemComment, outsider), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemService.blockCommentAuthor(itemComment, outsider), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseComment(accuse(itemComment, outsider)),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        // 질문 작성자도 아이템을 안 열었으면 같다
        assertError(() -> itemService.likeComment(itemComment, asker), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);

        itemService.likeComment(itemComment, owner);
        itemAccuseService.accuseComment(accuse(itemComment, owner));
        itemService.blockCommentAuthor(itemComment, owner);
        assertThat(itemService.getComments(questionId, viewer, 0, 20).content())
                .filteredOn(found -> found.id().equals(itemComment))
                .singleElement().extracting(ItemCommentsResponse::likeCount).isEqualTo(1L);
    }

    @Test
    @DisplayName("아이템을 숨기면 그 댓글에 공감·신고는 안 되지만, 작성자는 자기 댓글을 지울 수 있다")
    void 숨긴_아이템_댓글은_공감_불가_삭제는_가능() {
        Long itemComment = comment(questionId, null, viewer, itemId, "아이템 댓글").id();
        itemService.changeRecommendationVisibility(itemId, false);

        assertError(() -> itemService.likeComment(itemComment, owner), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseComment(accuse(itemComment, owner)),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);

        itemService.deleteComment(itemComment, viewer);
        assertError(() -> itemService.deleteComment(itemComment, viewer), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("아이템 댓글 알림은 등록자에게 가고, 질문 작성자는 그 아이템을 볼 수 있을 때만 받는다")
    void 아이템_댓글_알림() {
        Long written = comment(questionId, null, viewer, itemId, "아이템 댓글").id();
        assertThat(eventsOf(written)).singleElement().satisfies(event -> {
            assertThat(event.questionAuthorId()).isEqualTo(owner);
            assertThat(event.parentAuthorId()).isNull();
        });

        pointService.rewardForReview(asker, 2L, 300);
        itemService.unlockRecommendation(itemId, asker);
        Long afterUnlock = comment(questionId, null, viewer, itemId, "질문자도 봄").id();
        assertThat(eventsOf(afterUnlock)).extracting(ItemCommentAddedEvent::questionAuthorId)
                .containsExactlyInAnyOrder(owner, asker);
        assertThat(eventsOf(afterUnlock)).extracting(ItemCommentAddedEvent::parentAuthorId).containsOnlyNulls();
    }

    @Test
    @DisplayName("질문 작성자가 곧 아이템 등록자면 알림은 하나다")
    void 질문_작성자가_등록한_아이템_댓글_알림() {
        Long ownItem = itemService.createRecommendation(new CreateItemCommand(questionId, asker, "내 양말", null,
                null, List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        itemService.unlockRecommendation(ownItem, viewer);
        Long written = comment(questionId, null, viewer, ownItem, "질문자 아이템").id();

        assertThat(eventsOf(written)).singleElement()
                .extracting(ItemCommentAddedEvent::questionAuthorId, ItemCommentAddedEvent::parentAuthorId)
                .containsExactly(asker, null);
    }

    @Test
    @DisplayName("질문 작성자가 댓글 쓴 회원을 차단하면 그 사람에게는 알리지 않고, 아이템 등록자에게는 알린다")
    void 질문_작성자가_차단하면_등록자에게만_알린다() {
        Long plain = comment(questionId, null, viewer, null, "일반 댓글").id();
        itemService.blockCommentAuthor(plain, asker);
        pointService.rewardForReview(asker, 2L, 300);
        itemService.unlockRecommendation(itemId, asker);

        Long written = comment(questionId, null, viewer, itemId, "질문자가 차단").id();
        assertThat(eventsOf(written)).singleElement()
                .extracting(ItemCommentAddedEvent::questionAuthorId).isEqualTo(owner);
    }

    @Test
    @DisplayName("아이템 등록자가 댓글 쓴 회원을 차단하면 등록자에게는 알리지 않고, 아이템을 본 질문 작성자에게는 알린다")
    void 등록자가_차단하면_질문_작성자에게만_알린다() {
        Long plain = comment(questionId, null, viewer, null, "일반 댓글").id();
        itemService.blockCommentAuthor(plain, owner);
        pointService.rewardForReview(asker, 2L, 300);
        itemService.unlockRecommendation(itemId, asker);

        Long written = comment(questionId, null, viewer, itemId, "등록자가 차단").id();
        assertThat(eventsOf(written)).singleElement()
                .extracting(ItemCommentAddedEvent::questionAuthorId).isEqualTo(asker);
    }

    @Test
    @DisplayName("아이템 댓글의 답글은 부모에게 답글 알림이고, 질문 작성자는 아이템을 볼 수 있을 때만 새 댓글 알림을 받는다")
    void 아이템_대댓글_알림() {
        Long parent = comment(questionId, null, viewer, itemId, "부모").id();
        Long reply = comment(questionId, parent, owner, 999_999L, "답글").id();
        assertThat(eventsOf(reply)).singleElement().satisfies(event -> {
            assertThat(event.parentAuthorId()).isEqualTo(viewer);
            assertThat(event.questionAuthorId()).isNull();
        });

        pointService.rewardForReview(asker, 2L, 300);
        itemService.unlockRecommendation(itemId, asker);
        Long seenReply = comment(questionId, parent, owner, null, "질문자도 보는 답글").id();
        assertThat(eventsOf(seenReply)).singleElement().satisfies(event -> {
            assertThat(event.parentAuthorId()).isEqualTo(viewer);
            assertThat(event.questionAuthorId()).isEqualTo(asker);
        });

        Long askerParent = comment(questionId, null, asker, itemId, "질문자 댓글").id();
        Long toAsker = comment(questionId, askerParent, viewer, null, "질문자 댓글의 답글").id();
        assertThat(eventsOf(toAsker)).singleElement().satisfies(event -> {
            assertThat(event.parentAuthorId()).isEqualTo(asker);
            assertThat(event.questionAuthorId()).isEqualTo(asker);
        });
    }

    @Test
    @DisplayName("질문 글 댓글 알림은 아이템을 열었는지와 상관없이 지금과 같다")
    void 질문_글_댓글_알림() {
        Long written = comment(questionId, null, viewer, null, "질문 댓글").id();
        assertThat(eventsOf(written)).singleElement().satisfies(event -> {
            assertThat(event.questionAuthorId()).isEqualTo(asker);
            assertThat(event.parentAuthorId()).isNull();
        });
    }

    private ItemCommentsResponse comment(Long questionId, Long parentId, Long userId, Long itemId, String content) {
        return itemService.createComment(new CreateItemCommentCommand(questionId, parentId, userId, content, itemId));
    }

    private java.util.Map<Long, Long> listCounts(Long viewerId) {
        return itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20, viewerId)).content().stream()
                .filter(row -> row.id().equals(questionId) || row.commentCount() > 0)
                .collect(java.util.stream.Collectors.toMap(ItemsResponse::id, ItemsResponse::commentCount));
    }

    private List<Long> visibleIds(Long viewerId) {
        return itemService.getComments(questionId, viewerId, 0, 20).content().stream()
                .map(ItemCommentsResponse::id).toList();
    }

    private Long commentIdOf(String content, Long viewerId) {
        return itemService.getComments(questionId, viewerId, 0, 20).content().stream()
                .filter(comment -> content.equals(comment.content()))
                .map(ItemCommentsResponse::id)
                .findFirst()
                .orElseThrow();
    }

    private List<ItemCommentAddedEvent> eventsOf(Long commentId) {
        return events.stream(ItemCommentAddedEvent.class)
                .filter(event -> commentId.equals(event.commentId()))
                .toList();
    }

    private static CreateItemAccuseCommand accuse(Long commentId, Long userId) {
        return new CreateItemAccuseCommand(commentId, userId, "false_info", "허위 정보");
    }

    private static void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(expected);
    }
}
