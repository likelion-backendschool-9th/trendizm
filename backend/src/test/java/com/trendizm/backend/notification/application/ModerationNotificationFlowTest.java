package com.trendizm.backend.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.adapter.in.event.AccuseAutoHideListener;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.notification.adapter.in.event.NotificationDispatcher;
import com.trendizm.backend.notification.application.dto.NotificationsResponse;
import com.trendizm.backend.notification.application.port.NotificationService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

/**
 * 관리자 조치(숨김·삭제)와 신고 누적이 커밋된 뒤 알림이 만들어지는지 검사한다 (#86).
 * 알림은 커밋 뒤 알림 전용 스레드에서 만들어지므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 * 신고 기준 수는 테스트 설정의 trendizm.accuse.threshold=3
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM notifications", "DELETE FROM accuses", "DELETE FROM meme_comment_likes",
        "DELETE FROM meme_comments", "DELETE FROM meme_interpretation_votes", "DELETE FROM meme_interpretations",
        "DELETE FROM memes", "DELETE FROM users", "DELETE FROM accuse_settings"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ModerationNotificationFlowTest {

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeCommentService commentService;

    @Autowired
    private MemeModerationService moderationService;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationDispatcher notificationDispatcher;

    @Autowired
    private AccuseAutoHideListener autoHideListener;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long writer;
    private Long admin;
    private Long memeId;
    private Long interpretationId;

    /** writer가 "TMI" 문서를 만들며 해석 하나를 쓴다. admin은 관리자다 */
    @BeforeEach
    void setUp() {
        writer = register("writer");
        admin = register("admin");
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin);
        LookupInterpretationsResponse first = interpretationService.createInterpretation(new CreateMemeInterpretationCommand(
                "TMI", writer, "Too Much Information", "내용", "https://youtu.be/tmi01", null));
        memeId = first.memeId();
        interpretationId = first.id();
        awaitNotifications();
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

    private void accuse(String target, Long targetId, Long userId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(target, targetId, writer, userId, "hate", null));
        awaitNotifications();
    }

    @Test
    @DisplayName("관리자가 해석을 숨기면 작성자에게 사유를 담은 알림이 생긴다")
    void 해석_숨김_알림() {
        moderationService.changeInterpretationVisibility(interpretationId, true, "hate");
        awaitNotifications();

        List<NotificationsResponse> notifications = notificationsOf(writer);
        assertThat(notifications).hasSize(1);
        NotificationsResponse notification = notifications.getFirst();
        assertThat(notification.type()).isEqualTo("interpretation-hidden");
        assertThat(notification.memeId()).isEqualTo(memeId);
        assertThat(notification.interpretationId()).isEqualTo(interpretationId);
        assertThat(notification.targetId()).isEqualTo(interpretationId);
        assertThat(notification.message()).isEqualTo("작성한 의견이 ‘혐오·비하’ 사유로 숨김 처리됐어요.");
        assertThat(notificationService.getUnreadCount(writer)).isEqualTo(1);
    }

    @Test
    @DisplayName("관리자가 문서를 숨기면 문서를 처음 만든 회원에게 알림이 생기고, 이미 숨긴 문서를 다시 숨기면 알림이 없다")
    void 문서_숨김_알림() {
        moderationService.changeMemeVisibility(memeId, true, "ad");
        awaitNotifications();
        moderationService.changeMemeVisibility(memeId, true, "ad");
        awaitNotifications();

        List<NotificationsResponse> notifications = notificationsOf(writer);
        assertThat(notifications).hasSize(1);
        assertThat(notifications.getFirst().type()).isEqualTo("meme-hidden");
        assertThat(notifications.getFirst().interpretationId()).isNull();
        assertThat(notifications.getFirst().targetId()).isEqualTo(memeId);
        assertThat(notifications.getFirst().message()).isEqualTo("등록한 밈 문서가 ‘광고’ 사유로 숨김 처리됐어요.");
    }

    @Test
    @DisplayName("관리자가 댓글을 삭제하면 댓글 작성자에게 알림이 생긴다")
    void 댓글_삭제_알림() {
        Long commenter = register("commenter");
        Long commentId = commentService.createComment(
                new CreateMemeCommentCommand(interpretationId, null, commenter, "댓글")).id();

        moderationService.deleteComment(commentId, "etc");
        awaitNotifications();

        List<NotificationsResponse> notifications = notificationsOf(commenter);
        assertThat(notifications).hasSize(1);
        assertThat(notifications.getFirst().type()).isEqualTo("comment-deleted");
        assertThat(notifications.getFirst().memeId()).isEqualTo(memeId);
        assertThat(notifications.getFirst().targetId()).isEqualTo(commentId);
        assertThat(notifications.getFirst().message()).isEqualTo("작성한 댓글이 ‘기타’ 사유로 삭제됐어요.");
    }

    @Test
    @DisplayName("숨김 해제는 알리지 않는다")
    void 숨김_해제는_알림_없음() {
        moderationService.changeInterpretationVisibility(interpretationId, true, "hate");
        awaitNotifications();
        notificationService.markAsRead(writer, notificationsOf(writer).getFirst().id());

        moderationService.changeInterpretationVisibility(interpretationId, false, null);
        awaitNotifications();

        assertThat(notificationsOf(writer)).hasSize(1);
        assertThat(notificationService.getUnreadCount(writer)).isZero();
    }

    @Test
    @DisplayName("처리 대기 신고가 기준 수(3)에 닿으면 관리자에게만 알림이 생긴다")
    void 신고_누적_알림() {
        Long[] reporters = {register("r1"), register("r2"), register("r3")};
        accuse("meme_interpretations", interpretationId, reporters[0]);
        accuse("meme_interpretations", interpretationId, reporters[1]);
        assertThat(notificationsOf(admin)).isEmpty();

        accuse("meme_interpretations", interpretationId, reporters[2]);

        List<NotificationsResponse> notifications = notificationsOf(admin);
        assertThat(notifications).hasSize(1);
        NotificationsResponse notification = notifications.getFirst();
        assertThat(notification.type()).isEqualTo("accuse-reached");
        assertThat(notification.targetId()).isEqualTo(interpretationId);
        assertThat(notification.memeId()).isNull();
        assertThat(notification.count()).isEqualTo(3);
        assertThat(notification.message()).isEqualTo("밈 해석 신고가 3건 쌓였어요. 확인해 주세요.");
        assertThat(notificationsOf(writer)).isEmpty();
        for (Long reporter : reporters) {
            assertThat(notificationsOf(reporter)).isEmpty();
        }
    }

    @Test
    @DisplayName("신고 누적 자동 숨김(기준 3)으로 숨겨지면 관리자에게 자동 숨김 알림이 가고, 작성자에게는 숨김 알림이 한 번만 간다")
    void 자동_숨김_알림() {
        accuseService.changeAutoHideSetting(true, 3);
        try {
            for (String name : List.of("r1", "r2", "r3")) {
                accuse("meme_interpretations", interpretationId, register(name));
            }
            awaitAutoHide();

            assertThat(notificationsOf(admin)).extracting(NotificationsResponse::type, NotificationsResponse::message)
                    .containsExactlyInAnyOrder(
                            tuple("accuse-reached", "밈 해석 신고가 3건 쌓였어요. 확인해 주세요."),
                            tuple("accuse-auto-hidden", "밈 해석 신고가 3건 쌓여 자동으로 숨겼어요. 확인해 주세요."));
            assertThat(notificationsOf(admin)).filteredOn(n -> n.type().equals("accuse-auto-hidden"))
                    .extracting(NotificationsResponse::targetId, NotificationsResponse::count)
                    .containsExactly(tuple(interpretationId, 3));
            assertThat(notificationsOf(writer)).extracting(NotificationsResponse::message)
                    .containsExactly("작성한 의견이 ‘신고 누적’ 사유로 숨김 처리됐어요.");
        } finally {
            accuseService.changeAutoHideSetting(false, 10);
        }
    }

    /** 자동 숨김은 전용 스레드에서, 그 알림은 다시 알림 전용 스레드에서 저장된다. 둘 다 끝날 때까지 기다린다(최대 5초) */
    private void awaitAutoHide() {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!autoHideListener.isIdle()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("자동 숨김이 5초 안에 끝나지 않음");
            }
            Thread.onSpinWait();
        }
        awaitNotifications();
    }

    @Test
    @DisplayName("탈퇴했거나 알림 수신을 끈 관리자에게는 신고 알림을 만들지 않는다")
    void 신고_알림_받지_않는_관리자() {
        Long quietAdmin = register("quiet");
        Long leftAdmin = register("left");
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN', notify = false WHERE id = ?", quietAdmin);
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN', deleted_at = CURRENT_TIMESTAMP WHERE id = ?", leftAdmin);
        assertThat(memberService.getAdminIds()).containsExactlyInAnyOrder(admin, quietAdmin);

        for (String name : List.of("r1", "r2", "r3")) {
            accuse("memes", memeId, register(name));
        }

        assertThat(notificationsOf(admin)).extracting(NotificationsResponse::message)
                .containsExactly("밈 문서 신고가 3건 쌓였어요. 확인해 주세요.");
        assertThat(notificationsOf(quietAdmin)).isEmpty();
        assertThat(notificationsOf(leftAdmin)).isEmpty();
    }
}
