package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.item.application.dto.ItemAccuseTargetResponse;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 관리자의 아이템 처리(댓글 삭제·광고 표시·질문 글 숨김)와 신고 대상 조회 */
@SpringBootTest
@Transactional
class ItemModerationServiceTest {

    @Autowired
    private ItemModerationService moderationService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemAccuseService itemAccuseService;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Long asker;
    private Long recommender;
    private Long viewer;
    private Long questionId;
    private Long itemId;
    private Long commentId;
    private Long replyId;

    /** 질문 글 하나에 추천 아이템 하나, 댓글 하나와 그 대댓글 하나 */
    @BeforeEach
    void setUp() {
        asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        recommender = memberService.register(new RegisterMemberCommand("rec@test.com", "encoded", "추천자", false));
        viewer = memberService.register(new RegisterMemberCommand("viewer@test.com", "encoded", "구경꾼", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        itemId = itemService.createRecommendation(new CreateItemCommand(questionId, recommender, "울 양말", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        commentId = itemService.createComment(new CreateItemCommentCommand(questionId, null, recommender, "댓글")).id();
        replyId = itemService.createComment(new CreateItemCommentCommand(questionId, commentId, asker, "답글")).id();
    }

    /** 신고 저장 규칙은 AccuseServiceTest에서 보므로 여기서는 accuse에 바로 넣는다 */
    private void accuse(String target, Long targetId, Long userId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(target, targetId, null, userId, "hate", null));
    }

    private String closeAction(String target, Long targetId) {
        entityManager.flush();
        List<String> actions = jdbcTemplate.queryForList(
                "SELECT close_action FROM accuses WHERE target = ? AND target_id = ?", String.class, target, targetId);
        assertThat(actions).hasSize(1);
        return actions.get(0);
    }

    private List<ItemCommentsResponse> comments() {
        return itemService.getComments(questionId, viewer, 0, 20).content();
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("신고 대상 조회: 질문 글·추천 아이템·댓글의 작성자·내용·상태와 속한 질문 글을 준다. 없는 id는 빠진다")
    void 대상_조회() {
        itemService.changeQuestionVisibility(questionId, false);

        ItemAccuseTargetResponse question = moderationService.getQuestionTargets(List.of(questionId, -1L)).get(0);
        assertThat(question.authorId()).isEqualTo(asker);
        assertThat(question.title()).isEqualTo("양말 추천해주세요");
        assertThat(question.text()).isEqualTo("따뜻한 양말");
        assertThat(question.status()).isEqualTo("hidden");

        ItemAccuseTargetResponse item = moderationService.getRecommendationTargets(List.of(itemId)).get(0);
        assertThat(item.authorId()).isEqualTo(recommender);
        assertThat(item.title()).isEqualTo("울 양말");
        assertThat(item.status()).isEqualTo("public");
        assertThat(item.questionTitle()).isEqualTo("양말 추천해주세요");

        List<ItemAccuseTargetResponse> comments = moderationService.getCommentTargets(List.of(commentId, replyId, -1L));
        assertThat(comments).extracting(ItemAccuseTargetResponse::id).containsExactlyInAnyOrder(commentId, replyId);
        assertThat(comments).extracting(ItemAccuseTargetResponse::questionId).containsOnly(questionId);
        assertThat(comments).extracting(ItemAccuseTargetResponse::title).containsOnlyNulls();
        assertThat(comments).extracting(ItemAccuseTargetResponse::updatedAt).doesNotContainNull();
        assertThat(moderationService.getCommentTargets(List.of())).isEmpty();

        itemService.changeRecommendationVisibility(itemId, false);
        assertThat(moderationService.getRecommendationTargets(List.of(itemId)).get(0).status()).isEqualTo("hidden");
    }

    @Test
    @DisplayName("질문 글을 숨기면 그 글의 대기 신고가 숨김으로 닫힌다. 숨김을 풀 때는 신고를 닫지 않는다")
    void 질문_글_숨김() {
        accuse(ItemQuestion.TABLE_NAME, questionId, viewer);

        itemService.changeQuestionVisibility(questionId, true);
        assertThat(closeAction(ItemQuestion.TABLE_NAME, questionId)).isNull();

        itemService.changeQuestionVisibility(questionId, false);
        assertThat(closeAction(ItemQuestion.TABLE_NAME, questionId)).isEqualTo("HIDDEN");
    }

    @Test
    @DisplayName("댓글을 지우면 공감이 지워지고 삭제 표시가 되며, 대기 신고가 삭제로 닫힌다")
    void 댓글_삭제() {
        itemService.likeComment(commentId, viewer);
        accuse(ItemComment.TABLE_NAME, commentId, viewer);

        moderationService.deleteComment(commentId);

        assertThat(closeAction(ItemComment.TABLE_NAME, commentId)).isEqualTo("DELETED");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM item_comment_likes WHERE comment_id = ?",
                Long.class, commentId)).isZero();
        ItemAccuseTargetResponse target = moderationService.getCommentTargets(List.of(commentId)).get(0);
        assertThat(target.status()).isEqualTo("deleted");
        assertThat(target.updatedAt()).isNull();
    }

    @Test
    @DisplayName("지운 댓글은 살아 있는 대댓글이 있으면 내용·작성자 없이 \"삭제된 댓글\"로 남고, 대댓글이 없으면 목록에서 빠진다")
    void 삭제된_댓글_목록() {
        accuse(ItemComment.TABLE_NAME, commentId, viewer);
        assertThat(comments().get(0).accusedByMe()).isTrue();

        moderationService.deleteComment(commentId);

        List<ItemCommentsResponse> listed = comments();
        assertThat(listed).hasSize(1);
        ItemCommentsResponse deleted = listed.get(0);
        assertThat(deleted.deleted()).isTrue();
        assertThat(deleted.content()).isNull();
        assertThat(deleted.authorNickname()).isNull();
        assertThat(deleted.likeCount()).isZero();
        assertThat(deleted.accusedByMe()).isFalse();
        assertThat(itemService.getComments(questionId, recommender, 0, 20).content().get(0).mine()).isFalse();
        assertThat(deleted.replies()).extracting(ItemCommentsResponse::id).containsExactly(replyId);

        moderationService.deleteComment(replyId);

        assertThat(comments()).isEmpty();
        assertThat(itemService.getQuestion(questionId, viewer).commentCount()).isZero();
    }

    @Test
    @DisplayName("지운 대댓글은 목록과 댓글 수에서 빠진다")
    void 삭제된_대댓글() {
        moderationService.deleteComment(replyId);

        assertThat(comments().get(0).replies()).isEmpty();
        assertThat(itemService.getQuestion(questionId, viewer).commentCount()).isEqualTo(1);
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content().get(0).commentCount())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("작성자가 먼저 지운 댓글을 관리자가 지우면 남은 대기 신고만 삭제로 닫힌다. 대기 신고도 없으면 ITEM_COMMENT_NOT_FOUND")
    void 작성자가_지운_댓글() {
        accuse(ItemComment.TABLE_NAME, commentId, viewer);
        itemService.deleteComment(commentId, recommender);
        assertThat(closeAction(ItemComment.TABLE_NAME, commentId)).isNull();

        moderationService.deleteComment(commentId);

        assertThat(closeAction(ItemComment.TABLE_NAME, commentId)).isEqualTo("DELETED");
        assertError(() -> moderationService.deleteComment(commentId), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("지운 댓글에는 공감·신고·답글을 할 수 없고, 다시 지우면 ITEM_COMMENT_NOT_FOUND")
    void 삭제된_댓글_막기() {
        moderationService.deleteComment(commentId);

        assertError(() -> itemService.likeComment(commentId, viewer), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseComment(
                new CreateItemAccuseCommand(commentId, viewer, "hate", null)), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> itemService.createComment(new CreateItemCommentCommand(questionId, commentId, viewer, "답")),
                ItemErrorCode.ITEM_INVALID_PARENT_COMMENT);
        assertError(() -> moderationService.deleteComment(commentId), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> moderationService.deleteComment(-1L), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("광고로 표시하면 대기 신고가 광고 표시로 닫히고, 고른 값 뒤에 admin-marked가 붙어 잠긴 카드와 목록 미리보기에도 보인다")
    void 광고_표시() {
        accuse(Item.TABLE_NAME, itemId, viewer);

        moderationService.changeAdminAd(itemId, true);
        moderationService.changeAdminAd(itemId, true);

        assertThat(closeAction(Item.TABLE_NAME, itemId)).isEqualTo("AD_MARKED");
        entityManager.clear();
        ItemRecommendationsResponse locked = itemService.getRecommendations(questionId, viewer).get(0);
        assertThat(locked.locked()).isTrue();
        assertThat(locked.adDisclosures()).containsExactly("none", "admin-marked");
        assertThat(itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content().get(0)
                .topRecommendations().get(0).adDisclosures()).containsExactly("none", "admin-marked");
        assertThat(moderationService.getRecommendationTargets(List.of(itemId)).get(0).status()).isEqualTo("ad_marked");
    }

    @Test
    @DisplayName("광고 표시를 풀면 추천한 사람이 고른 값만 남고 신고는 닫지 않는다. 없는 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND")
    void 광고_표시_해제() {
        moderationService.changeAdminAd(itemId, true);
        accuse(Item.TABLE_NAME, itemId, viewer);

        moderationService.changeAdminAd(itemId, false);

        assertThat(closeAction(Item.TABLE_NAME, itemId)).isNull();
        entityManager.clear();
        assertThat(itemService.getRecommendations(questionId, viewer).get(0).adDisclosures()).containsExactly("none");
        assertError(() -> moderationService.changeAdminAd(-1L, true), ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
    }

    @Test
    @DisplayName("광고 표시 칸이 생기기 전에 등록한 아이템(NULL)도 표시하고 풀 수 있다")
    void 예전_아이템_광고_표시() {
        entityManager.flush();
        jdbcTemplate.update("UPDATE items SET ad_disclosures = NULL WHERE id = ?", itemId);
        entityManager.clear();

        moderationService.changeAdminAd(itemId, true);
        entityManager.flush();
        entityManager.clear();

        assertThat(itemService.getRecommendations(questionId, viewer).get(0).adDisclosures())
                .containsExactly("none", "admin-marked");
    }
}
