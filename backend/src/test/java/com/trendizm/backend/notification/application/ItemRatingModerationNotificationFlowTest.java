package com.trendizm.backend.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.notification.adapter.in.event.NotificationDispatcher;
import com.trendizm.backend.notification.application.dto.NotificationsResponse;
import com.trendizm.backend.notification.application.port.NotificationService;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

/**
 * 관리자가 아이템·평점의 글을 숨기거나 댓글을 지우면 커밋된 뒤 작성자에게 사유를 담은 알림이 가는지 검사한다 (#138).
 * 알림은 커밋 뒤 알림 전용 스레드에서 만들어지므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM notifications", "DELETE FROM item_comments", "DELETE FROM items",
        "DELETE FROM item_questions", "DELETE FROM ratings", "DELETE FROM rating_contents",
        "DELETE FROM point_lots", "DELETE FROM point_histories", "DELETE FROM point_wallets", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ItemRatingModerationNotificationFlowTest {

    @Autowired private AdminModerationService moderationService;
    @Autowired private ItemService itemService;
    @Autowired private RatingService ratingService;
    @Autowired private MemberService memberService;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationDispatcher notificationDispatcher;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long writer;
    private Long recommender;
    private Long commenter;
    private Long reviewer;
    private Long questionId;
    private Long itemId;
    private Long commentId;
    private Long reviewId;

    /** writer가 질문을 쓰고, recommender가 추천하고, commenter가 댓글을 쓰고, reviewer가 평점 후기를 쓴다 */
    @BeforeEach
    void setUp() {
        writer = register("writer");
        recommender = register("recommender");
        commenter = register("commenter");
        reviewer = register("reviewer");
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(writer, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        itemId = itemService.createRecommendation(new CreateItemCommand(questionId, recommender, "울 양말", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        commentId = itemService.createComment(new CreateItemCommentCommand(questionId, null, commenter, "댓글")).id();
        Long contentId = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "여름의 끝에서", null, null, null, null, null)).id();
        reviewId = ratingService.saveReview(new SaveRatingReviewCommand(contentId, reviewer, Sentiment.DISLIKE, 1,
                "전개가 너무 느려요", "본문", null, null)).review().id();
        awaitNotifications();
        // 준비하며 생긴 추천·댓글 알림(ItemActivityNotificationFlowTest에서 본다)은 지우고 관리자 조치 알림만 본다
        jdbcTemplate.update("DELETE FROM notifications");
    }

    private Long register(String name) {
        return memberService.register(new RegisterMemberCommand(name + "@test.com", "encoded", name, false));
    }

    /** 알림은 커밋 뒤 알림 전용 스레드에서 저장된다. 그 스레드가 일을 다 끝낼 때까지 기다린다(최대 5초) */
    private void awaitNotifications() {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!notificationDispatcher.isIdle()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("알림 저장이 5초 안에 끝나지 않음");
            }
            Thread.onSpinWait();
        }
    }

    private List<NotificationsResponse> notificationsOf(Long receiverId) {
        return notificationService.getNotifications(receiverId, 0, 20).content();
    }

    private NotificationsResponse onlyNotificationOf(Long receiverId) {
        List<NotificationsResponse> notifications = notificationsOf(receiverId);
        assertThat(notifications).hasSize(1);
        return notifications.getFirst();
    }

    @Test
    @DisplayName("질문 글을 숨기면 질문 작성자에게 사유를 담은 알림이 가고, 이미 숨긴 글을 다시 숨기면 알림이 없다")
    void 질문_숨김() {
        moderationService.changeVisibility("item-questions", questionId, true, "hate");
        awaitNotifications();
        moderationService.changeVisibility("item-questions", questionId, true, "hate");
        awaitNotifications();

        NotificationsResponse notification = onlyNotificationOf(writer);
        assertThat(notification.type()).isEqualTo("item-question-hidden");
        assertThat(notification.memeId()).isNull();
        assertThat(notification.targetId()).isEqualTo(questionId);
        assertThat(notification.message()).isEqualTo("작성한 질문 글이 ‘혐오·비하’ 사유로 숨김 처리됐어요.");
    }

    @Test
    @DisplayName("추천 아이템을 숨기면 질문 작성자가 아니라 추천한 회원에게 알림이 간다")
    void 추천_숨김() {
        moderationService.changeVisibility("item-recommendations", itemId, true, "ad");
        awaitNotifications();

        NotificationsResponse notification = onlyNotificationOf(recommender);
        assertThat(notification.type()).isEqualTo("item-recommendation-hidden");
        assertThat(notification.targetId()).isEqualTo(itemId);
        assertThat(notification.message()).isEqualTo("추천한 아이템이 ‘광고’ 사유로 숨김 처리됐어요.");
        assertThat(notificationsOf(writer)).isEmpty();
    }

    @Test
    @DisplayName("아이템 댓글을 지우면 댓글 작성자에게 알림이 가고, 이미 지운 댓글이면 다시 알리지 않는다")
    void 댓글_삭제() {
        moderationService.deleteComment("item-comments", commentId, "etc");
        awaitNotifications();

        NotificationsResponse notification = onlyNotificationOf(commenter);
        assertThat(notification.type()).isEqualTo("comment-deleted");
        assertThat(notification.memeId()).isNull();
        assertThat(notification.targetId()).isEqualTo(commentId);
        assertThat(notification.message()).isEqualTo("작성한 댓글이 ‘기타’ 사유로 삭제됐어요.");

        // 이미 지웠고 남은 신고도 없으면 없는 댓글로 본다(ItemModerationService.deleteComment). 알림도 늘지 않는다
        assertThatThrownBy(() -> moderationService.deleteComment("item-comments", commentId, "etc"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ItemErrorCode.ITEM_COMMENT_NOT_FOUND));
        awaitNotifications();
        assertThat(notificationsOf(commenter)).hasSize(1);
    }

    @Test
    @DisplayName("작성자가 먼저 지운 댓글을 관리자가 지우면 알림이 없고, 작성자가 지운 시각도 그대로 남는다 (#139 리뷰)")
    void 작성자가_먼저_지운_댓글() {
        itemService.deleteComment(commentId, commenter);
        LocalDateTime deletedByAuthor = deletedAt(commentId);

        assertThatThrownBy(() -> moderationService.deleteComment("item-comments", commentId, "etc"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ItemErrorCode.ITEM_COMMENT_NOT_FOUND));
        awaitNotifications();

        assertThat(notificationsOf(commenter)).isEmpty();
        assertThat(deletedAt(commentId)).isEqualTo(deletedByAuthor);
    }

    @Test
    @DisplayName("관리자 둘이 같은 질문 글을 숨겨도 작성자 알림은 한 번만 간다(글을 잠그고 바뀌었는지 판단한다)")
    void 동시에_숨김() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    moderationService.changeVisibility("item-questions", questionId, true, "hate");
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        awaitNotifications();

        assertThat(notificationsOf(writer)).hasSize(1);
    }

    private LocalDateTime deletedAt(Long id) {
        return jdbcTemplate.queryForObject("SELECT deleted_at FROM item_comments WHERE id = ?", LocalDateTime.class, id);
    }

    @Test
    @DisplayName("평점 후기를 숨기면 후기 작성자에게 알림이 가고, 숨김 해제는 알리지 않는다")
    void 후기_숨김() {
        moderationService.changeVisibility("rating-reviews", reviewId, true, "false_info");
        awaitNotifications();
        moderationService.changeVisibility("rating-reviews", reviewId, false, null);
        awaitNotifications();

        NotificationsResponse notification = onlyNotificationOf(reviewer);
        assertThat(notification.type()).isEqualTo("rating-review-hidden");
        assertThat(notification.targetId()).isEqualTo(reviewId);
        assertThat(notification.message()).isEqualTo("작성한 평점 후기가 ‘허위 정보’ 사유로 숨김 처리됐어요.");
    }

    @Test
    @DisplayName("알림 수신을 끈 회원에게는 관리자 조치 알림도 가지 않는다")
    void 수신_끔() {
        jdbcTemplate.update("UPDATE users SET notify = false WHERE id = ?", writer);

        moderationService.changeVisibility("item-questions", questionId, true, "hate");
        awaitNotifications();

        assertThat(notificationsOf(writer)).isEmpty();
    }
}
