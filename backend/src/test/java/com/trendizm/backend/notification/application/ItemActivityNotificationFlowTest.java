package com.trendizm.backend.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.notification.adapter.in.event.NotificationDispatcher;
import com.trendizm.backend.notification.application.dto.NotificationsResponse;
import com.trendizm.backend.notification.application.port.NotificationService;
import com.trendizm.backend.point.application.port.PointService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;

/**
 * 아이템 질문 글에 추천·댓글·답글이 달리거나 추천이 처음 열리면 커밋된 뒤 알림이 가는지 검사한다 (#138).
 * 알림은 커밋 뒤 알림 전용 스레드에서 만들어지므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM notifications", "DELETE FROM item_user_blocks", "DELETE FROM item_comments", "DELETE FROM point_lots", "DELETE FROM point_histories",
        "DELETE FROM point_wallets", "DELETE FROM item_unlocks", "DELETE FROM items", "DELETE FROM item_questions",
        "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ItemActivityNotificationFlowTest {

    @Autowired private ItemService itemService;
    @Autowired private MemberService memberService;
    @Autowired private PointService pointService;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationDispatcher notificationDispatcher;

    private Long asker;
    private Long recommender;
    private Long viewer;
    private Long questionId;

    /** asker가 질문 글을 쓴다 */
    @BeforeEach
    void setUp() {
        asker = register("asker");
        recommender = register("recommender");
        viewer = register("viewer");
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "겨울 양말 추천해주세요", "따뜻한 양말")).id();
        awaitNotifications();
    }

    private Long register(String name) {
        return memberService.register(new RegisterMemberCommand(name + "@test.com", "encoded", name, false));
    }

    private Long recommend(Long userId) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, userId, "비밀 상품 이름", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
    }

    private Long comment(Long userId, Long parentId) {
        return itemService.createComment(new CreateItemCommentCommand(questionId, parentId, userId, "댓글")).id();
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

    @Test
    @DisplayName("추천 아이템이 달리면 질문 작성자에게 질문 제목으로 알리고, 잠긴 아이템 이름은 알림에 넣지 않는다")
    void 추천_등록() {
        recommend(recommender);
        awaitNotifications();

        List<NotificationsResponse> notifications = notificationsOf(asker);
        assertThat(notifications).hasSize(1);
        NotificationsResponse notification = notifications.getFirst();
        assertThat(notification.type()).isEqualTo("item-recommendation");
        assertThat(notification.targetId()).isEqualTo(questionId);
        assertThat(notification.subject()).isEqualTo("겨울 양말 추천해주세요");
        assertThat(notification.message()).isEqualTo("‘겨울 양말 추천해주세요’ 질문에 새 추천 아이템이 등록됐어요.")
                .doesNotContain("비밀 상품 이름");
    }

    @Test
    @DisplayName("질문 작성자가 자기 질문에 추천·댓글을 달면 알림이 없다")
    void 내_글에_내가() {
        recommend(asker);
        comment(asker, null);
        awaitNotifications();

        assertThat(notificationsOf(asker)).isEmpty();
    }

    @Test
    @DisplayName("댓글이 달리면 질문 작성자에게, 답글이 달리면 부모 댓글 작성자와 질문 작성자에게 각각 알린다")
    void 댓글과_답글() {
        Long parent = comment(recommender, null);
        awaitNotifications();
        comment(viewer, parent);
        awaitNotifications();

        assertThat(notificationsOf(asker)).extracting(NotificationsResponse::type)
                .containsExactly("item-comment", "item-comment");
        List<NotificationsResponse> toParent = notificationsOf(recommender);
        assertThat(toParent).hasSize(1);
        assertThat(toParent.getFirst().type()).isEqualTo("item-reply");
        assertThat(toParent.getFirst().targetId()).isEqualTo(questionId);
        assertThat(toParent.getFirst().message()).isEqualTo("‘겨울 양말 추천해주세요’ 질문에 쓴 댓글에 답글이 달렸어요.");
    }

    @Test
    @DisplayName("질문 작성자가 차단한 회원이 댓글·추천을 달면 질문 작성자에게 알리지 않는다")
    void 차단한_회원의_댓글과_추천() {
        Long first = comment(recommender, null);
        awaitNotifications();
        itemService.blockCommentAuthor(first, asker);

        comment(recommender, null);
        recommend(recommender);
        awaitNotifications();

        assertThat(notificationsOf(asker)).extracting(NotificationsResponse::type).containsExactly("item-comment");
    }

    @Test
    @DisplayName("부모 댓글 작성자가 차단한 회원이 답글을 달면 답글 알림은 없고, 차단하지 않은 질문 작성자에게는 댓글 알림이 간다")
    void 차단한_회원의_답글() {
        Long parent = comment(viewer, null);
        Long blockedComment = comment(recommender, null);
        awaitNotifications();
        itemService.blockCommentAuthor(blockedComment, viewer);

        comment(recommender, parent);
        awaitNotifications();

        assertThat(notificationsOf(viewer)).isEmpty();
        assertThat(notificationsOf(asker)).extracting(NotificationsResponse::type)
                .containsExactly("item-comment", "item-comment", "item-comment");
    }

    @Test
    @DisplayName("질문 작성자의 댓글에 답글이 달리면 답글 알림 하나만 간다")
    void 질문_작성자_댓글에_답글() {
        Long parent = comment(asker, null);
        comment(viewer, parent);
        awaitNotifications();

        assertThat(notificationsOf(asker)).extracting(NotificationsResponse::type).containsExactly("item-reply");
    }

    @Test
    @DisplayName("추천을 처음 열면 추천한 회원에게 받은 포인트와 함께 알리고, 다시 열거나 자기 추천을 열면 알리지 않는다")
    void 잠금_해제() {
        Long itemId = recommend(recommender);
        awaitNotifications();
        pointService.rewardForReview(viewer, 1L, 300);

        itemService.unlockRecommendation(itemId, viewer);
        itemService.unlockRecommendation(itemId, viewer);
        itemService.unlockRecommendation(itemId, recommender);
        awaitNotifications();

        List<NotificationsResponse> notifications = notificationsOf(recommender);
        assertThat(notifications).hasSize(1);
        NotificationsResponse notification = notifications.getFirst();
        assertThat(notification.type()).isEqualTo("item-unlocked");
        assertThat(notification.targetId()).isEqualTo(questionId);
        assertThat(notification.count()).isEqualTo(100);
        assertThat(notification.message()).isEqualTo("‘겨울 양말 추천해주세요’ 질문에 추천한 아이템을 누군가 열어 100P를 받았어요.");
    }

    @Test
    @DisplayName("포인트가 모자라 열지 못하면 알림이 없다")
    void 잠금_해제_실패() {
        Long itemId = recommend(recommender);
        awaitNotifications();

        assertThatThrownBy(() -> itemService.unlockRecommendation(itemId, viewer)).isInstanceOf(RuntimeException.class);
        awaitNotifications();

        assertThat(notificationsOf(recommender)).isEmpty();
    }
}
