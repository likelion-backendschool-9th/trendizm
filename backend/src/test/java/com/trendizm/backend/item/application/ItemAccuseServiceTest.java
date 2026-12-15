package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.UpdateItemCommentCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.port.PointService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 질문 글·추천 아이템·댓글 신고. 신고 저장 규칙(사유·중복 등)은 AccuseServiceTest에서 본다 */
@SpringBootTest
@Transactional
class ItemAccuseServiceTest {

    @Autowired
    private ItemAccuseService itemAccuseService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private PointService pointService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long asker;
    private Long recommender;
    private Long reporter;
    private Long questionId;
    private Long itemId;
    private Long commentId;

    /** 질문 글 하나에 추천 아이템 하나, 댓글 하나. 신고할 회원(reporter)에게는 열람할 포인트를 넣어 둔다 */
    @BeforeEach
    void setUp() {
        asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        recommender = memberService.register(new RegisterMemberCommand("rec@test.com", "encoded", "추천자", false));
        reporter = memberService.register(new RegisterMemberCommand("reporter@test.com", "encoded", "신고자", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        itemId = itemService.createRecommendation(new CreateItemCommand(questionId, recommender, "울 양말", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        commentId = itemService.createComment(new CreateItemCommentCommand(questionId, null, recommender, "댓글")).id();
        pointService.rewardForReview(reporter, 1L, 1000);
    }

    private CreateItemAccuseCommand command(Long targetId, Long userId) {
        return new CreateItemAccuseCommand(targetId, userId, "false_info", "허위 정보");
    }

    private long accuses(String target, Long targetId, Long userId, Long targetUserId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = ? AND target_id = ? AND user_id = ? AND target_user_id = ?",
                Long.class, target, targetId, userId, targetUserId);
    }

    /** 신고 당시 글(accuses.target_content). 남기지 않았으면 null */
    private String targetContent(String target, Long targetId, Long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT target_content FROM accuses WHERE target = ? AND target_id = ? AND user_id = ?",
                String.class, target, targetId, userId);
    }

    private long allAccuses() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class);
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("질문 글을 신고하면 대상은 item_questions, 신고받은 회원은 질문한 회원으로 저장된다")
    void 질문_글_신고() {
        itemAccuseService.accuseQuestion(command(questionId, reporter));

        assertThat(ItemQuestion.TABLE_NAME).isEqualTo("item_questions");
        assertThat(accuses(ItemQuestion.TABLE_NAME, questionId, reporter, asker)).isEqualTo(1);
        // 질문 글은 수정 기능이 없어 당시 글을 남기지 않는다
        assertThat(targetContent(ItemQuestion.TABLE_NAME, questionId, reporter)).isNull();
    }

    @Test
    @DisplayName("열어 본 추천 아이템을 신고하면 대상은 items, 신고받은 회원은 등록한 회원으로 저장된다")
    void 추천_아이템_신고() {
        itemService.unlockRecommendation(itemId, reporter);

        itemAccuseService.accuseRecommendation(command(itemId, reporter));

        assertThat(Item.TABLE_NAME).isEqualTo("items");
        assertThat(accuses(Item.TABLE_NAME, itemId, reporter, recommender)).isEqualTo(1);
        assertThat(targetContent(Item.TABLE_NAME, itemId, reporter)).isNull();
    }

    @Test
    @DisplayName("열어 보지 않은 추천 아이템은 신고할 수 없다 (ITEM_ACCUSE_NOT_UNLOCKED)")
    void 잠긴_추천_아이템_신고() {
        assertError(() -> itemAccuseService.accuseRecommendation(command(itemId, reporter)),
                ItemErrorCode.ITEM_ACCUSE_NOT_UNLOCKED);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("등록한 회원은 열람 기록이 없어도 열람 검사가 아니라 자기 글 신고로 막힌다 (ACCUSE_OWN_TARGET)")
    void 내_추천_아이템_신고() {
        assertError(() -> itemAccuseService.accuseRecommendation(command(itemId, recommender)),
                AccuseErrorCode.ACCUSE_OWN_TARGET);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("댓글을 신고하면 대상은 item_comments, 신고받은 회원은 댓글 작성자로 저장된다. 대댓글도 같다")
    void 댓글_신고() {
        Long replyId = itemService.createComment(
                new CreateItemCommentCommand(questionId, commentId, asker, "답글")).id();

        itemAccuseService.accuseComment(command(commentId, reporter));
        itemAccuseService.accuseComment(command(replyId, reporter));

        assertThat(ItemComment.TABLE_NAME).isEqualTo("item_comments");
        assertThat(accuses(ItemComment.TABLE_NAME, commentId, reporter, recommender)).isEqualTo(1);
        assertThat(accuses(ItemComment.TABLE_NAME, replyId, reporter, asker)).isEqualTo(1);
    }

    @Test
    @DisplayName("댓글 신고는 신고 당시 댓글 내용을 남기고, 작성자가 그 뒤에 고쳐도 남긴 글은 바뀌지 않는다")
    void 댓글_신고_당시_글() {
        itemAccuseService.accuseComment(command(commentId, reporter));
        itemService.updateComment(new UpdateItemCommentCommand(commentId, recommender, "고친 댓글"));

        assertThat(targetContent(ItemComment.TABLE_NAME, commentId, reporter)).isEqualTo("댓글");
    }

    @Test
    @DisplayName("질문한 회원·댓글 작성자는 자기 글을 신고할 수 없다 (ACCUSE_OWN_TARGET)")
    void 자기_글_신고() {
        assertError(() -> itemAccuseService.accuseQuestion(command(questionId, asker)), AccuseErrorCode.ACCUSE_OWN_TARGET);
        assertError(() -> itemAccuseService.accuseComment(command(commentId, recommender)),
                AccuseErrorCode.ACCUSE_OWN_TARGET);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("없는 대상은 각각 ITEM_QUESTION_NOT_FOUND, ITEM_RECOMMENDATION_NOT_FOUND, ITEM_COMMENT_NOT_FOUND")
    void 없는_대상_신고() {
        assertError(() -> itemAccuseService.accuseQuestion(command(-1L, reporter)), ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseRecommendation(command(-1L, reporter)),
                ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseComment(command(-1L, reporter)), ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("관리자가 숨긴 질문 글은 글·추천 아이템·댓글 모두 없는 대상으로 본다")
    void 숨긴_질문_글_신고() {
        itemService.unlockRecommendation(itemId, reporter);
        itemService.changeQuestionVisibility(questionId, false);

        assertError(() -> itemAccuseService.accuseQuestion(command(questionId, reporter)),
                ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseRecommendation(command(itemId, reporter)),
                ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
        assertError(() -> itemAccuseService.accuseComment(command(commentId, reporter)),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("같은 대상을 다시 신고하면 accuse의 ACCUSE_ALREADY_EXISTS가 그대로 나간다")
    void 중복_신고() {
        itemAccuseService.accuseQuestion(command(questionId, reporter));

        assertError(() -> itemAccuseService.accuseQuestion(new CreateItemAccuseCommand(questionId, reporter, "ad", null)),
                AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("신고한 질문 글·추천 아이템·댓글은 신고한 회원에게만 accusedByMe가 true로 보인다. 댓글에는 내 댓글인지(mine)도 담긴다")
    void 내가_신고했는지() {
        itemService.unlockRecommendation(itemId, reporter);
        itemAccuseService.accuseQuestion(command(questionId, reporter));
        itemAccuseService.accuseRecommendation(command(itemId, reporter));
        itemAccuseService.accuseComment(command(commentId, reporter));

        assertThat(itemService.getQuestion(questionId, reporter).accusedByMe()).isTrue();
        assertThat(itemService.getQuestion(questionId, asker).accusedByMe()).isFalse();
        assertThat(itemService.getQuestion(questionId, null).accusedByMe()).isFalse();
        assertThat(itemService.getRecommendations(questionId, reporter)).singleElement()
                .satisfies(item -> assertThat(item.accusedByMe()).isTrue());
        assertThat(itemService.getRecommendations(questionId, asker)).singleElement()
                .satisfies(item -> assertThat(item.accusedByMe()).isFalse());
        assertThat(itemService.getComments(questionId, reporter, 0, 10).content()).singleElement()
                .satisfies(comment -> {
                    assertThat(comment.accusedByMe()).isTrue();
                    assertThat(comment.mine()).isFalse();
                });
        assertThat(itemService.getComments(questionId, recommender, 0, 10).content()).singleElement()
                .satisfies(comment -> {
                    assertThat(comment.accusedByMe()).isFalse();
                    assertThat(comment.mine()).isTrue();
                });
    }
}
