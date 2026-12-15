package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.trendizm.backend.admin.application.event.AdminAutoHiddenEvent;
import com.trendizm.backend.admin.application.event.AdminContentModeratedEvent;
import com.trendizm.backend.lookup.application.event.MemeContentModeratedEvent;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 처리. 대상 종류에 맞는 도메인으로 나눠 주는지와, 처리하면 신고가 그 처리로 닫히는지를 본다.
 * 각 처리의 자세한 규칙은 도메인 테스트(MemeModerationServiceTest, ItemModerationServiceTest)에서 본다.
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class AdminModerationServiceTest {

    @Autowired private AdminModerationService moderationService;
    @Autowired private AccuseService accuseService;
    @Autowired private MemberService memberService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;
    @Autowired private MemeCommentRepository memeCommentRepository;
    @Autowired private ItemService itemService;
    @Autowired private RatingService ratingService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationEvents events;

    private Long writer;
    private Long reporter;
    private Meme meme;
    private MemeInterpretation opinion;
    private MemeComment memeComment;
    private Long questionId;
    private Long itemId;
    private Long itemCommentId;
    private Long reviewId;

    @BeforeEach
    void setUp() {
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "작성자", false));
        reporter = memberService.register(new RegisterMemberCommand("reporter@test.com", "encoded", "신고자", false));
        meme = memeRepository.save(Meme.create("TMI", writer, "https://youtu.be/tmi01", "TMI 뜻"));
        opinion = interpretationRepository.save(MemeInterpretation.create(meme.getId(), writer, "너무 많은 정보", "설명"));
        memeComment = memeCommentRepository.save(MemeComment.create(opinion.getId(), null, writer, "밈 댓글"));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(writer, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        itemId = itemService.createRecommendation(new CreateItemCommand(questionId, writer, "울 양말", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        itemCommentId = itemService.createComment(new CreateItemCommentCommand(questionId, null, writer, "댓글")).id();
        Long contentId = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "여름의 끝에서", null, null, null, null, null)).id();
        reviewId = ratingService.saveReview(new SaveRatingReviewCommand(contentId, writer, Sentiment.DISLIKE, 1,
                "전개가 너무 느려요", "본문", null, null)).review().id();
    }

    private void accuse(String target, Long targetId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(target, targetId, null, reporter, "hate", null));
    }

    private String closeAction(String target, Long targetId) {
        entityManager.flush();
        return jdbcTemplate.queryForObject("SELECT close_action FROM accuses WHERE target = ? AND target_id = ?",
                String.class, target, targetId);
    }

    private String status(String table, Long id) {
        entityManager.flush();
        return jdbcTemplate.queryForObject("SELECT status FROM " + table + " WHERE id = ?", String.class, id);
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("숨김: 밈 문서·의견, 질문 글, 추천 아이템, 평점 후기를 숨기면 대기 신고가 숨김으로 닫히고, 숨김을 풀 수도 있다")
    void 숨김() {
        accuse(Meme.TABLE_NAME, meme.getId());
        accuse(MemeInterpretation.TABLE_NAME, opinion.getId());
        accuse(ItemQuestion.TABLE_NAME, questionId);
        accuse(Item.TABLE_NAME, itemId);
        accuse(Rating.TABLE_NAME, reviewId);

        moderationService.changeVisibility("memes", meme.getId(), true, "hate");
        moderationService.changeVisibility("meme-interpretations", opinion.getId(), true, "hate");
        moderationService.changeVisibility("item-questions", questionId, true, "hate");
        moderationService.changeVisibility("item-recommendations", itemId, true, "ad");
        moderationService.changeVisibility("rating-reviews", reviewId, true, "etc");

        assertThat(closeAction(Meme.TABLE_NAME, meme.getId())).isEqualTo("HIDDEN");
        assertThat(closeAction(MemeInterpretation.TABLE_NAME, opinion.getId())).isEqualTo("HIDDEN");
        assertThat(closeAction(ItemQuestion.TABLE_NAME, questionId)).isEqualTo("HIDDEN");
        assertThat(closeAction(Item.TABLE_NAME, itemId)).isEqualTo("HIDDEN");
        assertThat(closeAction(Rating.TABLE_NAME, reviewId)).isEqualTo("HIDDEN");
        assertThat(status("items", itemId)).isEqualTo("HIDDEN");
        assertThat(status("ratings", reviewId)).isEqualTo("HIDDEN");
        assertThat(memeRepository.findById(meme.getId())).get().extracting(Meme::isHidden).isEqualTo(true);
        // 관리자가 직접 숨긴 것은 자동 숨김 관리자 알림(#215) 대상이 아니다
        assertThat(events.stream(AdminAutoHiddenEvent.class)).isEmpty();

        moderationService.changeVisibility("memes", meme.getId(), false, null);
        moderationService.changeVisibility("item-questions", questionId, false, null);
        moderationService.changeVisibility("item-recommendations", itemId, false, null);
        moderationService.changeVisibility("rating-reviews", reviewId, false, null);

        assertThat(memeRepository.findById(meme.getId())).get().extracting(Meme::isHidden).isEqualTo(false);
        assertThat(itemService.getQuestion(questionId, null).id()).isEqualTo(questionId);
        assertThat(status("items", itemId)).isEqualTo("PUBLIC");
        assertThat(status("ratings", reviewId)).isEqualTo("PUBLIC");
    }

    @Test
    @DisplayName("숨기거나 지울 때 사유가 없거나 목록에 없으면 모든 종류에서 ADMIN_INVALID_MODERATION_REASON이고 신고도 닫지 않는다")
    void 잘못된_사유() {
        accuse(Rating.TABLE_NAME, reviewId);
        for (String reason : new String[] {null, "", "spam"}) {
            for (String type : new String[] {"memes", "meme-interpretations", "item-questions", "item-recommendations",
                    "rating-reviews"}) {
                assertError(() -> moderationService.changeVisibility(type, reviewId, true, reason),
                        AdminErrorCode.ADMIN_INVALID_MODERATION_REASON);
            }
            for (String type : new String[] {"meme-comments", "item-comments"}) {
                assertError(() -> moderationService.deleteComment(type, itemCommentId, reason),
                        AdminErrorCode.ADMIN_INVALID_MODERATION_REASON);
            }
        }

        assertThat(closeAction(Rating.TABLE_NAME, reviewId)).isNull();
        assertThat(status("ratings", reviewId)).isEqualTo("PUBLIC");
    }

    @Test
    @DisplayName("숨김이 없는 종류(댓글)는 ADMIN_ACTION_NOT_SUPPORTED, 잘못된 종류는 ADMIN_INVALID_ACCUSE_TYPE")
    void 숨김_없는_종류() {
        for (String type : new String[] {"item-comments", "meme-comments"}) {
            assertError(() -> moderationService.changeVisibility(type, 1L, true, "hate"),
                    AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
        }
        assertError(() -> moderationService.changeVisibility("items", 1L, true, "hate"),
                AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
    }

    @Test
    @DisplayName("경고: 문서의 단어에 경고를 걸면 대기 신고가 경고로 닫히고, 풀 수도 있다. 없는 문서면 ADMIN_TARGET_NOT_FOUND")
    void 경고() {
        accuse(Meme.TABLE_NAME, meme.getId());

        moderationService.changeWarning(meme.getId(), true);

        assertThat(closeAction(Meme.TABLE_NAME, meme.getId())).isEqualTo("WARNED");
        assertThat(memeRepository.findById(meme.getId())).get().extracting(Meme::isWarned).isEqualTo(true);

        moderationService.changeWarning(meme.getId(), false);

        assertThat(memeRepository.findById(meme.getId())).get().extracting(Meme::isWarned).isEqualTo(false);
        assertError(() -> moderationService.changeWarning(-1L, true), AdminErrorCode.ADMIN_TARGET_NOT_FOUND);
    }

    @Test
    @DisplayName("댓글 삭제: 밈 댓글·아이템 댓글을 지우면 대기 신고가 삭제로 닫힌다. 댓글이 아닌 종류는 ADMIN_ACTION_NOT_SUPPORTED")
    void 댓글_삭제() {
        accuse(MemeComment.TABLE_NAME, memeComment.getId());
        accuse(ItemComment.TABLE_NAME, itemCommentId);

        moderationService.deleteComment("meme-comments", memeComment.getId(), "hate");
        moderationService.deleteComment("item-comments", itemCommentId, "hate");

        assertThat(closeAction(MemeComment.TABLE_NAME, memeComment.getId())).isEqualTo("DELETED");
        assertThat(closeAction(ItemComment.TABLE_NAME, itemCommentId)).isEqualTo("DELETED");
        assertError(() -> moderationService.deleteComment("item-comments", itemCommentId, "hate"),
                ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        assertError(() -> moderationService.deleteComment("memes", meme.getId(), "hate"),
                AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
    }

    @Test
    @DisplayName("광고 표시: 추천 아이템을 광고로 표시하면 대기 신고가 광고 표시로 닫힌다")
    void 광고_표시() {
        accuse(Item.TABLE_NAME, itemId);

        moderationService.changeAdminAd(itemId, true);

        assertThat(closeAction(Item.TABLE_NAME, itemId)).isEqualTo("AD_MARKED");
        assertThat(itemService.getRecommendations(questionId, reporter).get(0).adDisclosures()).contains("admin-marked");
    }

    @Test
    @DisplayName("신고 누적 자동 숨김: 대기 신고를 '자동 숨김'으로 닫고 사유 '신고 누적'으로 숨긴다(작성자 알림 이벤트에 그 사유가 담긴다). "
            + "숨긴 대상마다 닫은 신고 수를 담은 관리자 알림 이벤트가 하나씩 나간다")
    void 자동_숨김() {
        accuse("memes", meme.getId());
        accuse("item_questions", questionId);
        accuse("ratings", reviewId);

        moderationService.autoHide("memes", meme.getId());
        moderationService.autoHide("item_questions", questionId);
        moderationService.autoHide("ratings", reviewId);

        assertThat(status("memes", meme.getId())).isEqualTo("HIDDEN");
        assertThat(List.of(closeAction("memes", meme.getId()), closeAction("item_questions", questionId),
                closeAction("ratings", reviewId))).containsOnly("AUTO_HIDDEN");
        assertThat(events.stream(MemeContentModeratedEvent.class))
                .extracting(MemeContentModeratedEvent::reasonLabel).containsExactly("신고 누적");
        assertThat(events.stream(AdminContentModeratedEvent.class))
                .extracting(AdminContentModeratedEvent::reasonLabel).containsExactly("신고 누적", "신고 누적");
        assertThat(events.stream(AdminAutoHiddenEvent.class)).containsExactly(
                new AdminAutoHiddenEvent("memes", meme.getId(), 1),
                new AdminAutoHiddenEvent("item_questions", questionId, 1),
                new AdminAutoHiddenEvent("ratings", reviewId, 1));
    }

    @Test
    @DisplayName("신고 누적 자동 숨김: 숨김이 없는 댓글이나 대기 신고가 없는 대상(이미 처리됨)은 건드리지 않는다")
    void 자동_숨김_안_하는_대상() {
        accuse("meme_comments", memeComment.getId());

        moderationService.autoHide("meme_comments", memeComment.getId());
        moderationService.autoHide("memes", meme.getId());

        assertThat(closeAction("meme_comments", memeComment.getId())).isNull();
        assertThat(status("memes", meme.getId())).isEqualTo("PUBLIC");
        assertThat(events.stream(MemeContentModeratedEvent.class)).isEmpty();
        assertThat(events.stream(AdminAutoHiddenEvent.class)).isEmpty();
    }

    @Test
    @DisplayName("신고 누적 자동 숨김: 관리자가 먼저 닫았으면 숨기지 않고 이벤트도 내지 않는다")
    void 자동_숨김_이미_처리됨() {
        accuse("memes", meme.getId());
        assertThat(accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId(), "hidden")).isEqualTo(1);

        moderationService.autoHide("memes", meme.getId());

        assertThat(status("memes", meme.getId())).isEqualTo("PUBLIC");
        assertThat(closeAction("memes", meme.getId())).isEqualTo("HIDDEN");
        assertThat(events.stream(MemeContentModeratedEvent.class)).isEmpty();
        assertThat(events.stream(AdminContentModeratedEvent.class)).isEmpty();
        assertThat(events.stream(AdminAutoHiddenEvent.class)).isEmpty();
    }

    @Test
    @DisplayName("신고 누적 자동 숨김: 관리자가 이미 숨긴 글에 새 신고가 겹치면 그 신고만 자동 숨김으로 닫고, 숨김·작성자 알림·관리자 알림은 다시 내지 않는다")
    void 자동_숨김_이미_숨긴_글() {
        accuse("memes", meme.getId());
        moderationService.changeVisibility("memes", meme.getId(), true, "hate");
        events.clear();
        accuseService.accuseLookupMeme(new CreateAccuseCommand("memes", meme.getId(), null, 987_654L, "ad", null));

        moderationService.autoHide("memes", meme.getId());

        assertThat(status("memes", meme.getId())).isEqualTo("HIDDEN");
        assertThat(jdbcTemplate.queryForList(
                "SELECT close_action FROM accuses WHERE target = 'memes' AND target_id = ? ORDER BY id",
                String.class, meme.getId())).containsExactly("HIDDEN", "AUTO_HIDDEN");
        assertThat(events.stream(MemeContentModeratedEvent.class)).isEmpty();
        assertThat(events.stream(AdminAutoHiddenEvent.class)).isEmpty();
    }
}
