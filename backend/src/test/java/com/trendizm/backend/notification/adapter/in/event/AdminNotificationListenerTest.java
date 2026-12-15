package com.trendizm.backend.notification.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.notification.domain.enums.NotificationType;
import com.trendizm.backend.rating.domain.entity.Rating;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminNotificationListenerTest {

    @Test
    @DisplayName("대상 이름은 각 엔티티의 테이블 이름과 같다 (notification은 다른 도메인 엔티티를 참조할 수 없어 값을 적어 둔다)")
    void 테이블_이름() {
        assertThat(AdminNotificationListener.ITEM_QUESTIONS).isEqualTo(ItemQuestion.TABLE_NAME);
        assertThat(AdminNotificationListener.ITEMS).isEqualTo(Item.TABLE_NAME);
        assertThat(AdminNotificationListener.ITEM_COMMENTS).isEqualTo(ItemComment.TABLE_NAME);
        assertThat(AdminNotificationListener.RATINGS).isEqualTo(Rating.TABLE_NAME);
    }

    @Test
    @DisplayName("대상과 조치에 맞는 알림 종류를 고르고, 맞지 않는 조합은 알림을 만들지 않는다")
    void 알림_종류() {
        assertThat(AdminNotificationListener.moderatedType("item_questions", "hidden"))
                .isEqualTo(NotificationType.ITEM_QUESTION_HIDDEN);
        assertThat(AdminNotificationListener.moderatedType("items", "hidden"))
                .isEqualTo(NotificationType.ITEM_RECOMMENDATION_HIDDEN);
        assertThat(AdminNotificationListener.moderatedType("ratings", "hidden"))
                .isEqualTo(NotificationType.RATING_REVIEW_HIDDEN);
        assertThat(AdminNotificationListener.moderatedType("item_comments", "deleted"))
                .isEqualTo(NotificationType.COMMENT_DELETED);
        assertThat(AdminNotificationListener.moderatedType("item_comments", "hidden")).isNull();
        assertThat(AdminNotificationListener.moderatedType("items", "deleted")).isNull();
        assertThat(AdminNotificationListener.moderatedType("memes", "hidden")).isNull();
    }

    @Test
    @DisplayName("새 알림 종류의 이름은 notifications.type 칼럼 길이(30) 안이다")
    void 이름_길이() {
        for (NotificationType type : NotificationType.values()) {
            assertThat(type.name().length()).as(type.name()).isLessThanOrEqualTo(30);
        }
    }
}
