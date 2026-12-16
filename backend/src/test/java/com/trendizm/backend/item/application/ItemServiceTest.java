package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemAdjacentResponse;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionConditionsResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.ItemResponse;
import com.trendizm.backend.item.application.dto.ItemsBlocksResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemCommentSort;
import com.trendizm.backend.item.application.port.ItemQuestionSort;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.persistence.EntityManager;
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
class ItemServiceTest {

    /** 회원 테이블에 없는 id (탈퇴 등으로 찾을 수 없는 회원) */
    private static final Long UNKNOWN_MEMBER = 999_999L;

    @Autowired
    private ItemService itemService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private EntityManager entityManager;

    private Long asker;
    private Long recommender;

    @BeforeEach
    void setUp() {
        asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        recommender = memberService.register(new RegisterMemberCommand("rec@test.com", "encoded", "추천자", false));
    }

    private Long question(ItemSubcategory subcategory) {
        return itemService.createQuestion(
                new CreateItemQuestionCommand(asker, subcategory, "양말 추천해주세요", "따뜻한 양말을 찾아요")).id();
    }

    private Long comment(Long questionId, Long parentId, Long userId) {
        return itemService.createComment(new CreateItemCommentCommand(questionId, parentId, userId, "댓글")).id();
    }

    private ItemRecommendationsResponse recommend(Long questionId, Long userId) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, userId, "포근 양말", "무신사",
                12000, List.of("화이트", "폭신한 재질"), "정말 따뜻해요", "https://img.test/a.jpg",
                "https://shop.test/a",
                List.of(ItemAdDisclosure.NONE)));
    }

    private static void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("질문 글을 만들면 소분류로 대분류가 정해지고, 작성자에게는 mine = true다")
    void 질문_작성() {
        ItemsResponse.Create created = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.SHOES, "운동화", "추천해 주세요"));

        assertThat(created.category().slug()).isEqualTo("fashion");
        assertThat(created.subcategory().slug()).isEqualTo("shoes");
        assertThat(created.subcategory().label()).isEqualTo("신발");
        assertThat(created.authorNickname()).isEqualTo("질문자");
        assertThat(created.mine()).isTrue();
        assertThat(itemService.getQuestion(created.id(), null).mine()).isFalse();
        assertThat(itemService.getQuestion(created.id(), recommender).mine()).isFalse();
    }

    @Test
    @DisplayName("목록은 공개 글만 최신순으로 보여 주고, 대분류·소분류로 거른다")
    void 질문_목록() {
        Long socks = question(ItemSubcategory.CLOTHING);
        Long shoes = question(ItemSubcategory.SHOES);
        Long perfume = question(ItemSubcategory.PERFUME);
        Long hidden = question(ItemSubcategory.CLOTHING);
        itemService.changeQuestionVisibility(hidden, false);

        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content())
                .extracting(ItemsResponse::id)
                .containsExactly(perfume, shoes, socks);
        assertThat(itemService.getQuestions(new ItemQuestionQuery(ItemCategory.FASHION, null, 0, 20)).content())
                .extracting(ItemsResponse::id)
                .containsExactly(shoes, socks);
        assertThat(itemService.getQuestions(
                new ItemQuestionQuery(ItemCategory.FASHION, ItemSubcategory.CLOTHING, 0, 20)).content())
                .extracting(ItemsResponse::id)
                .containsExactly(socks);
    }

    @Test
    @DisplayName("목록에 작성자 닉네임, 댓글 수(대댓글 포함), 추천 아이템 수를 담는다")
    void 질문_목록_개수() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long parent = comment(questionId, null, recommender);
        comment(questionId, parent, asker);
        recommend(questionId, recommender);

        PageResponse<ItemsResponse> page = itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20));

        assertThat(page.content()).singleElement().satisfies(summary -> {
            assertThat(summary.authorNickname()).isEqualTo("질문자");
            assertThat(summary.commentCount()).isEqualTo(2);
            assertThat(summary.recommendationCount()).isEqualTo(1);
            assertThat(summary.contentPreview()).isEqualTo("따뜻한 양말을 찾아요");
        });
    }

    @Test
    @DisplayName("대분류와 맞지 않는 소분류로 거르면 ITEM_CATEGORY_MISMATCH")
    void 카테고리_불일치() {
        assertError(() -> itemService.getQuestions(
                        new ItemQuestionQuery(ItemCategory.BEAUTY, ItemSubcategory.CLOTHING, 0, 20)),
                ItemErrorCode.ITEM_CATEGORY_MISMATCH);
    }

    @Test
    @DisplayName("숨긴 글은 상세·댓글·추천 조회와 쓰기에서 ITEM_QUESTION_NOT_FOUND이고, 숨김을 풀면 다시 보인다")
    void 숨긴_글() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        itemService.changeQuestionVisibility(questionId, false);

        assertError(() -> itemService.getQuestion(questionId, null), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertError(() -> itemService.getComments(questionId, null, 0, 20), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertError(() -> itemService.getRecommendations(questionId, null), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertError(() -> comment(questionId, null, recommender), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertError(() -> recommend(questionId, recommender), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);

        itemService.changeQuestionVisibility(questionId, true);
        assertThat(itemService.getQuestion(questionId, null).id()).isEqualTo(questionId);
    }

    @Test
    @DisplayName("없는 글을 숨기면 ITEM_QUESTION_NOT_FOUND")
    void 없는_글_숨김() {
        assertError(() -> itemService.changeQuestionVisibility(UNKNOWN_MEMBER, false),
                ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
    }

    @Test
    @DisplayName("댓글 목록은 최신순이고, 댓글마다 대댓글을 오래된 순으로 담는다")
    void 댓글_목록() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long first = comment(questionId, null, recommender);
        Long second = comment(questionId, null, asker);
        Long reply = comment(questionId, first, asker);
        Long secondReply = comment(questionId, first, recommender);

        PageResponse<ItemCommentsResponse> comments = itemService.getComments(questionId, null, 0, 20);

        assertThat(comments.totalElements()).as("page는 댓글(대댓글 제외) 기준").isEqualTo(2);
        assertThat(comments.content()).extracting(ItemCommentsResponse::id).containsExactly(second, first);
        assertThat(comments.content().get(0).replies()).isEmpty();
        ItemCommentsResponse firstComment = comments.content().get(1);
        assertThat(firstComment.authorNickname()).isEqualTo("추천자");
        assertThat(firstComment.replies()).extracting(ItemCommentsResponse::id).containsExactly(reply, secondReply);
        assertThat(firstComment.replies().get(0).parentId()).isEqualTo(first);
        assertThat(firstComment.replies().get(0).authorNickname()).isEqualTo("질문자");
    }

    @Test
    @DisplayName("대댓글에 답글을 달거나 다른 글의 댓글에 답글을 달면 ITEM_INVALID_PARENT_COMMENT")
    void 잘못된_대댓글() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long other = question(ItemSubcategory.SHOES);
        Long parent = comment(questionId, null, recommender);
        Long reply = comment(questionId, parent, asker);

        assertError(() -> comment(questionId, reply, recommender), ItemErrorCode.ITEM_INVALID_PARENT_COMMENT);
        assertError(() -> comment(other, parent, recommender), ItemErrorCode.ITEM_INVALID_PARENT_COMMENT);
        assertError(() -> comment(questionId, UNKNOWN_MEMBER, recommender), ItemErrorCode.ITEM_INVALID_PARENT_COMMENT);
    }

    @Test
    @DisplayName("댓글 공감은 한 사람당 한 번이고, 공감 수와 내가 공감했는지를 보여 준다")
    void 댓글_공감() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long commentId = comment(questionId, null, recommender);
        Long replyId = comment(questionId, commentId, recommender);

        itemService.likeComment(commentId, asker);
        itemService.likeComment(commentId, asker);
        itemService.likeComment(commentId, recommender);
        itemService.likeComment(replyId, asker);

        ItemCommentsResponse seenByAsker = itemService.getComments(questionId, asker, 0, 20).content().get(0);
        assertThat(seenByAsker.likeCount()).isEqualTo(2);
        assertThat(seenByAsker.likedByMe()).isTrue();
        assertThat(seenByAsker.replies().get(0).likeCount()).isEqualTo(1);
        assertThat(seenByAsker.replies().get(0).likedByMe()).isTrue();

        ItemCommentsResponse seenByGuest = itemService.getComments(questionId, null, 0, 20).content().get(0);
        assertThat(seenByGuest.likedByMe()).isFalse();
    }

    @Test
    @DisplayName("공감을 취소하면 공감 수가 줄고, 공감하지 않은 댓글을 취소해도 오류가 나지 않는다")
    void 댓글_공감_취소() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long commentId = comment(questionId, null, recommender);
        itemService.likeComment(commentId, asker);

        itemService.unlikeComment(commentId, asker);
        itemService.unlikeComment(commentId, asker);

        ItemCommentsResponse comment = itemService.getComments(questionId, asker, 0, 20).content().get(0);
        assertThat(comment.likeCount()).isZero();
        assertThat(comment.likedByMe()).isFalse();
    }

    @Test
    @DisplayName("없는 댓글이나 숨긴 글의 댓글에 공감하면 ITEM_COMMENT_NOT_FOUND")
    void 공감_대상_없음() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long commentId = comment(questionId, null, recommender);
        itemService.changeQuestionVisibility(questionId, false);

        assertError(() -> itemService.likeComment(UNKNOWN_MEMBER, asker), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemService.likeComment(commentId, asker), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("작성자를 차단하면 그 회원의 질문 글이 목록에서 빠지고, 상세는 authorBlocked = true, 차단하지 않은 사람·비로그인에게는 그대로다")
    void 차단_질문_목록() {
        Long askerQuestion = question(ItemSubcategory.CLOTHING);
        Long third = memberService.register(new RegisterMemberCommand("third@test.com", "encoded", "세번째", false));

        itemService.blockQuestionAuthor(askerQuestion, recommender);
        itemService.blockQuestionAuthor(askerQuestion, recommender);

        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20, recommender)).content())
                .extracting(ItemsResponse::id).doesNotContain(askerQuestion);
        assertThat(itemService.getQuestions(new ItemQuestionQuery(ItemCategory.FASHION, ItemSubcategory.CLOTHING, 0, 20,
                recommender)).content()).extracting(ItemsResponse::id).doesNotContain(askerQuestion);
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20, third)).content())
                .extracting(ItemsResponse::id).contains(askerQuestion);
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content())
                .extracting(ItemsResponse::id).contains(askerQuestion);

        assertThat(itemService.getQuestion(askerQuestion, recommender).authorBlocked()).isTrue();
        assertThat(itemService.getQuestion(askerQuestion, third).authorBlocked()).isFalse();
        assertThat(itemService.getBlocks(recommender)).extracting(ItemsBlocksResponse::nickname).containsExactly("질문자");
    }

    @Test
    @DisplayName("차단한 회원의 댓글은 자리만 남고 내용·닉네임이 가려지며, 추천 아이템은 목록에서 빠진다")
    void 차단_댓글_추천() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long commentId = comment(questionId, null, recommender);
        recommend(questionId, recommender);

        itemService.blockCommentAuthor(commentId, asker);

        ItemCommentsResponse hidden = itemService.getComments(questionId, asker, 0, 20).content().get(0);
        assertThat(hidden.blocked()).isTrue();
        assertThat(hidden.content()).isNull();
        assertThat(hidden.authorNickname()).isNull();
        assertThat(itemService.getComments(questionId, null, 0, 20).content().get(0).blocked()).isFalse();

        assertThat(itemService.getRecommendations(questionId, asker)).isEmpty();
        assertThat(itemService.getRecommendations(questionId, null)).hasSize(1);
    }

    @Test
    @DisplayName("내 글의 작성자를 차단하면 ITEM_BLOCK_SELF. 차단을 풀면 다시 보이고, 남의 차단은 풀 수 없다(ITEM_BLOCK_NOT_FOUND)")
    void 차단_거절과_해제() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long itemId = recommend(questionId, recommender).id();
        assertError(() -> itemService.blockQuestionAuthor(questionId, asker), ItemErrorCode.ITEM_BLOCK_SELF);

        itemService.blockRecommendationAuthor(itemId, asker);
        Long blockId = itemService.getBlocks(asker).get(0).id();
        assertError(() -> itemService.unblock(blockId, recommender), ItemErrorCode.ITEM_BLOCK_NOT_FOUND);

        itemService.unblock(blockId, asker);
        assertThat(itemService.getBlocks(asker)).isEmpty();
        assertThat(itemService.getRecommendations(questionId, asker)).hasSize(1);
        assertError(() -> itemService.unblock(blockId, asker), ItemErrorCode.ITEM_BLOCK_NOT_FOUND);
    }

    @Test
    @DisplayName("질문자가 해결 표시를 하면 상세와 목록에 solved = true로 보이고, 다시 풀 수 있다. 같은 요청을 두 번 해도 오류가 없다")
    void 해결_표시() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        assertThat(itemService.getQuestion(questionId, null).solved()).isFalse();

        itemService.changeSolved(questionId, asker, true);
        itemService.changeSolved(questionId, asker, true);
        assertThat(itemService.getQuestion(questionId, null).solved()).isTrue();
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content())
                .filteredOn(summary -> summary.id().equals(questionId))
                .singleElement()
                .extracting(ItemsResponse::solved)
                .isEqualTo(true);

        itemService.changeSolved(questionId, asker, false);
        itemService.changeSolved(questionId, asker, false);
        assertThat(itemService.getQuestion(questionId, null).solved()).isFalse();
    }

    @Test
    @DisplayName("질문자가 아니면 ITEM_SOLVE_FORBIDDEN, 없거나 숨긴 글이면 ITEM_QUESTION_NOT_FOUND")
    void 해결_표시_거절() {
        Long questionId = question(ItemSubcategory.CLOTHING);

        assertError(() -> itemService.changeSolved(questionId, recommender, true), ItemErrorCode.ITEM_SOLVE_FORBIDDEN);
        assertError(() -> itemService.changeSolved(UNKNOWN_MEMBER, asker, true), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);

        itemService.changeQuestionVisibility(questionId, false);
        assertError(() -> itemService.changeSolved(questionId, asker, true), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
    }

    @Test
    @DisplayName("질문자가 찾는 조건은 적은 칸만 앞뒤 공백을 지워 저장하고, 보이는 글자가 없는 칸(NBSP·폭 없는 공백 포함)은 null이다. 조건 없이 쓴 글은 모두 null이다")
    void 찾는_조건() {
        Long withConditions = itemService.createQuestion(new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING,
                "양말 추천해주세요", "따뜻한 양말을 찾아요",
                new ItemQuestionConditionsResponse(" 세련된 ", "화이트", "\u200B", "\u00A0 "))).id();

        ItemQuestionConditionsResponse saved = itemService.getQuestion(withConditions, null).conditions();
        assertThat(saved).isEqualTo(new ItemQuestionConditionsResponse("세련된", "화이트", null, null));
        assertThat(itemService.getQuestion(question(ItemSubcategory.CLOTHING), null).conditions())
                .isEqualTo(ItemQuestionConditionsResponse.EMPTY);
    }

    @Test
    @DisplayName("좋아요는 한 사람당 한 번이고, 상세에 수와 내가 눌렀는지를 보여 준다. 취소하면 줄고, 안 누른 글을 취소해도 오류가 없다")
    void 질문_좋아요() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long third = memberService.register(new RegisterMemberCommand("third@test.com", "encoded", "세번째", false));

        itemService.likeQuestion(questionId, recommender);
        itemService.likeQuestion(questionId, recommender);
        itemService.likeQuestion(questionId, third);

        ItemResponse seenByRecommender = itemService.getQuestion(questionId, recommender);
        assertThat(seenByRecommender.likeCount()).isEqualTo(2);
        assertThat(seenByRecommender.likedByMe()).isTrue();
        assertThat(itemService.getQuestion(questionId, asker).likedByMe()).isFalse();
        assertThat(itemService.getQuestion(questionId, null).likedByMe()).isFalse();

        itemService.unlikeQuestion(questionId, recommender);
        itemService.unlikeQuestion(questionId, recommender);
        itemService.unlikeQuestion(questionId, asker);

        ItemResponse afterCancel = itemService.getQuestion(questionId, recommender);
        assertThat(afterCancel.likeCount()).isEqualTo(1);
        assertThat(afterCancel.likedByMe()).isFalse();
    }

    @Test
    @DisplayName("내 글에 좋아요를 누르면 ITEM_QUESTION_LIKE_OWN_QUESTION, 없거나 숨긴 글이면 ITEM_QUESTION_NOT_FOUND")
    void 질문_좋아요_거절() {
        Long questionId = question(ItemSubcategory.CLOTHING);

        assertError(() -> itemService.likeQuestion(questionId, asker), ItemErrorCode.ITEM_QUESTION_LIKE_OWN_QUESTION);
        assertError(() -> itemService.likeQuestion(UNKNOWN_MEMBER, recommender), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);

        itemService.changeQuestionVisibility(questionId, false);
        assertError(() -> itemService.likeQuestion(questionId, recommender), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
    }

    @Test
    @DisplayName("목록은 최신·오래된·추천 수·좋아요 순이다. 수가 같으면 id가 큰 글이 먼저고, 숨긴 아이템은 추천 수에서 빠진다. 대분류·소분류·차단도 유지된다")
    void 질문_목록_정렬() {
        Long third = memberService.register(new RegisterMemberCommand("sort-third@test.com", "encoded", "세번째", false));
        Long fourth = memberService.register(new RegisterMemberCommand("sort-fourth@test.com", "encoded", "네번째", false));

        Long older = question(ItemSubcategory.CLOTHING);
        Long hiddenItems = question(ItemSubcategory.CLOTHING);
        Long tiedRec = question(ItemSubcategory.CLOTHING);
        Long popular = question(ItemSubcategory.CLOTHING);
        Long beauty = question(ItemSubcategory.PERFUME);
        Long blocked = itemService.createQuestion(new CreateItemQuestionCommand(
                recommender, ItemSubcategory.CLOTHING, "차단될 질문", "내용")).id();
        Long hiddenQuestion = question(ItemSubcategory.CLOTHING);
        itemService.changeQuestionVisibility(hiddenQuestion, false);

        itemService.likeQuestion(older, third);
        recommend(older, recommender);

        itemService.changeRecommendationVisibility(recommend(hiddenItems, recommender).id(), false);
        itemService.changeRecommendationVisibility(recommend(hiddenItems, recommender).id(), false);

        recommend(tiedRec, recommender);
        itemService.likeQuestion(tiedRec, fourth);

        recommend(popular, recommender);
        recommend(popular, recommender);
        itemService.changeRecommendationVisibility(recommend(popular, recommender).id(), false);
        itemService.likeQuestion(popular, third);
        itemService.likeQuestion(popular, fourth);

        recommend(beauty, recommender);
        recommend(beauty, recommender);
        recommend(beauty, recommender);

        recommend(blocked, asker);
        recommend(blocked, asker);
        recommend(blocked, asker);
        recommend(blocked, asker);
        itemService.blockQuestionAuthor(blocked, third);

        assertThat(ids(new ItemQuestionQuery(null, null, 0, 20)))
                .containsExactly(blocked, beauty, popular, tiedRec, hiddenItems, older);
        assertThat(ids(new ItemQuestionQuery(null, null, 0, 20, null, ItemQuestionSort.OLDEST)))
                .containsExactly(older, hiddenItems, tiedRec, popular, beauty, blocked);
        assertThat(ids(new ItemQuestionQuery(null, null, 0, 20, null, ItemQuestionSort.RECOMMENDATIONS)))
                .containsExactly(blocked, beauty, popular, tiedRec, older, hiddenItems);
        assertThat(ids(new ItemQuestionQuery(null, null, 0, 20, null, ItemQuestionSort.LIKES)))
                .containsExactly(popular, tiedRec, older, blocked, beauty, hiddenItems);
        assertThat(ids(new ItemQuestionQuery(ItemCategory.FASHION, ItemSubcategory.CLOTHING, 0, 20, third,
                ItemQuestionSort.RECOMMENDATIONS)))
                .containsExactly(popular, tiedRec, older, hiddenItems);
        assertThat(ids(new ItemQuestionQuery(ItemCategory.FASHION, null, 0, 20, null, ItemQuestionSort.LIKES)))
                .containsExactly(popular, tiedRec, older, blocked, hiddenItems);
    }

    private List<Long> ids(ItemQuestionQuery query) {
        return itemService.getQuestions(query).content().stream().map(ItemsResponse::id).toList();
    }

    @Test
    @DisplayName("추천 아이템은 등록자에게는 열린 상태, 다른 사람과 비로그인에게는 잠긴 상태(아이템 정보 null)로 보인다")
    void 추천_아이템_잠금() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        ItemRecommendationsResponse created = recommend(questionId, recommender);
        assertThat(created.locked()).isFalse();
        assertThat(created.mine()).isTrue();

        ItemRecommendationsResponse own = itemService.getRecommendations(questionId, recommender).get(0);
        assertThat(own.locked()).isFalse();
        assertThat(own.title()).isEqualTo("포근 양말");
        assertThat(own.tags()).as("jsonb 칼럼에 저장한 태그").containsExactly("화이트", "폭신한 재질");

        for (Long viewer : new Long[] {asker, null}) {
            ItemRecommendationsResponse locked = itemService.getRecommendations(questionId, viewer).get(0);
            assertThat(locked.locked()).isTrue();
            assertThat(locked.mine()).isFalse();
            assertThat(locked.title()).isNull();
            assertThat(locked.seller()).isNull();
            assertThat(locked.description()).isNull();
            assertThat(locked.imageUrl()).isNull();
            assertThat(locked.linkUrl()).isNull();
            assertThat(locked.price()).isNull();
            assertThat(locked.tags()).isNull();
            assertThat(locked.unlockPrice()).isEqualTo(100);
            assertThat(locked.authorNickname()).isEqualTo("추천자");
        }
    }

    @Test
    @DisplayName("회원 정보를 찾을 수 없는 작성자는 '탈퇴한 회원'으로 보인다")
    void 탈퇴한_회원() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        comment(questionId, null, UNKNOWN_MEMBER);

        assertThat(itemService.getComments(questionId, null, 0, 20).content().get(0).authorNickname())
                .isEqualTo("탈퇴한 회원");
    }

    @Test
    @DisplayName("조회수는 회원마다 글 하나에 한 번만, 비로그인은 볼 때마다 오르고, 목록에도 같은 조회수가 보인다")
    void 조회수() {
        Long questionId = question(ItemSubcategory.CLOTHING);

        assertThat(itemService.getQuestion(questionId, null).viewCount()).isEqualTo(1);
        assertThat(itemService.getQuestion(questionId, null).viewCount()).isEqualTo(2);
        assertThat(itemService.getQuestion(questionId, asker).viewCount()).isEqualTo(3);
        assertThat(itemService.getQuestion(questionId, asker).viewCount()).isEqualTo(3);
        assertThat(itemService.getQuestion(questionId, recommender).viewCount()).isEqualTo(4);
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content().get(0).viewCount())
                .isEqualTo(4);
        // 다른 글은 따로 센다
        assertThat(itemService.getQuestion(question(ItemSubcategory.SHOES), asker).viewCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이전 글은 먼저 올라온 글, 다음 글은 나중에 올라온 글이고 숨긴 글은 건너뛴다. 끝이면 null")
    void 이전_다음_글() {
        Long first = question(ItemSubcategory.CLOTHING);
        Long hidden = question(ItemSubcategory.SHOES);
        Long middle = question(ItemSubcategory.BAGS);
        Long last = question(ItemSubcategory.CLOTHING);
        itemService.changeQuestionVisibility(hidden, false);

        ItemAdjacentResponse ofMiddle = itemService.getAdjacentQuestions(middle);
        assertThat(ofMiddle.previous().id()).isEqualTo(first);
        assertThat(ofMiddle.next().id()).isEqualTo(last);
        assertThat(ofMiddle.next().title()).isEqualTo("양말 추천해주세요");

        assertThat(itemService.getAdjacentQuestions(first).previous()).isNull();
        assertThat(itemService.getAdjacentQuestions(last).next()).isNull();
        assertError(() -> itemService.getAdjacentQuestions(hidden), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
    }

    @Test
    @DisplayName("댓글 공감순은 공감 많은 댓글이 먼저 오고, 같으면 최신 댓글이 먼저 온다. 대댓글은 그대로 댓글 아래에 있다")
    void 댓글_공감순() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long older = comment(questionId, null, asker);
        Long popular = comment(questionId, null, asker);
        Long newer = comment(questionId, null, recommender);
        Long reply = comment(questionId, popular, recommender);
        itemService.likeComment(popular, asker);
        itemService.likeComment(popular, recommender);
        itemService.likeComment(older, asker);
        itemService.likeComment(reply, asker);

        List<ItemCommentsResponse> byLikes =
                itemService.getComments(questionId, null, ItemCommentSort.LIKES, 0, 20).content();
        assertThat(byLikes).extracting(ItemCommentsResponse::id).containsExactly(popular, older, newer);
        assertThat(byLikes.get(0).replies()).extracting(ItemCommentsResponse::id).containsExactly(reply);

        assertThat(itemService.getComments(questionId, null, ItemCommentSort.LATEST, 0, 20).content())
                .extracting(ItemCommentsResponse::id).containsExactly(newer, popular, older);
        assertThat(itemService.getComments(questionId, null, ItemCommentSort.LIKES, 0, 2).totalElements())
                .as("페이지 개수는 대댓글을 빼고 센다").isEqualTo(3);
    }

    @Test
    @DisplayName("추천한 사람이 고른 광고 표시는 잠긴 아이템과 목록 미리보기에도 보인다")
    void 광고_표시() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long itemId = itemService.createRecommendation(new CreateItemCommand(questionId, recommender, "협찬 양말", null,
                null, List.of(), "설명", null, null, List.of(ItemAdDisclosure.PAID_AD))).id();

        assertThat(itemService.getRecommendations(questionId, null)).singleElement().satisfies(item -> {
            assertThat(item.locked()).isTrue();
            assertThat(item.adDisclosures()).containsExactly("paid-ad");
        });
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content())
                .filteredOn(question -> question.id().equals(questionId))
                .singleElement().satisfies(question -> assertThat(question.topRecommendations())
                        .singleElement().satisfies(preview -> {
                            assertThat(preview.id()).isEqualTo(itemId);
                            assertThat(preview.adDisclosures()).containsExactly("paid-ad");
                        }));
    }

    @Test
    @DisplayName("대가는 여러 개 고를 수 있고(중복은 하나로, enum 순서로 저장), 해당 없음을 섞으면 ITEM_AD_DISCLOSURE_CONFLICT")
    void 광고_표시_조합() {
        Long questionId = question(ItemSubcategory.CLOTHING);

        assertThat(recommendWith(questionId, ItemAdDisclosure.AFFILIATE, ItemAdDisclosure.FREE_PRODUCT,
                ItemAdDisclosure.AFFILIATE).adDisclosures()).containsExactly("free-product", "affiliate");
        assertError(() -> recommendWith(questionId, ItemAdDisclosure.NONE, ItemAdDisclosure.PAID_AD),
                ItemErrorCode.ITEM_AD_DISCLOSURE_CONFLICT);
    }

    @Test
    @DisplayName("광고 표시 칸이 생기기 전에 등록한 아이템(null)은 상세와 목록 미리보기에서 해당 없음이다")
    void 예전_아이템_광고_표시() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long itemId = recommendWith(questionId, ItemAdDisclosure.PAID_AD).id();
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE items SET ad_disclosures = NULL WHERE id = " + itemId).executeUpdate();
        entityManager.clear();

        assertThat(itemService.getRecommendations(questionId, null)).singleElement()
                .satisfies(item -> assertThat(item.adDisclosures()).containsExactly("none"));
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content())
                .filteredOn(question -> question.id().equals(questionId))
                .singleElement().satisfies(question -> assertThat(question.topRecommendations())
                        .singleElement().satisfies(preview ->
                                assertThat(preview.adDisclosures()).containsExactly("none")));
    }

    @Test
    @DisplayName("없앤 항목인 직접 구매(SELF_PAID)로 저장된 아이템은 상세와 목록 미리보기에서 해당 없음이고, 관리자 광고 표시는 그대로 읽는다")
    void 직접_구매로_저장된_아이템() {
        Long questionId = question(ItemSubcategory.CLOTHING);
        Long itemId = recommendWith(questionId, ItemAdDisclosure.PAID_AD).id();
        storeAdDisclosures(itemId, "[\"SELF_PAID\"]");

        assertThat(itemService.getRecommendations(questionId, null)).singleElement()
                .satisfies(item -> assertThat(item.adDisclosures()).containsExactly("none"));
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content())
                .filteredOn(question -> question.id().equals(questionId))
                .singleElement().satisfies(question -> assertThat(question.topRecommendations())
                        .singleElement().satisfies(preview ->
                                assertThat(preview.adDisclosures()).containsExactly("none")));

        storeAdDisclosures(itemId, "[\"SELF_PAID\", \"ADMIN_MARKED\"]");
        assertThat(itemService.getRecommendations(questionId, null)).singleElement()
                .satisfies(item -> assertThat(item.adDisclosures()).containsExactly("none", "admin-marked"));
    }

    /** 엔티티로는 만들 수 없는 예전 값을 DB에 직접 넣는다 */
    private void storeAdDisclosures(Long itemId, String json) {
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE items SET ad_disclosures = '" + json + "' FORMAT JSON WHERE id = " + itemId)
                .executeUpdate();
        entityManager.clear();
    }

    private ItemRecommendationsResponse recommendWith(Long questionId, ItemAdDisclosure... adDisclosures) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, recommender, "양말", null, null,
                List.of(), "설명", null, null, List.of(adDisclosures)));
    }
}
