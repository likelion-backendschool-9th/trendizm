package com.trendizm.backend.notification.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.rating.domain.entity.Rating;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 알림 도메인은 다른 도메인 엔티티를 참조할 수 없어 신고 대상 이름을 문자열로 적어 둔다.
 * 엔티티의 테이블 이름 상수가 바뀌면 알림이 "게시물"로 뭉뚱그려지거나 관리자 조치 알림이 사라지므로, 둘이 같은지 확인한다.
 */
class AccuseNotificationListenerTest {

    @Test
    @DisplayName("신고 알림의 대상 이름이 모든 신고 대상 엔티티의 테이블 이름과 맞는다")
    void 신고_대상_이름() {
        assertThat(AccuseNotificationListener.TARGET_LABELS).containsExactlyInAnyOrderEntriesOf(Map.of(
                Meme.TABLE_NAME, "밈 문서",
                MemeInterpretation.TABLE_NAME, "밈 해석",
                MemeComment.TABLE_NAME, "밈 댓글",
                ItemQuestion.TABLE_NAME, "아이템 질문 글",
                Item.TABLE_NAME, "추천 아이템",
                ItemComment.TABLE_NAME, "아이템 댓글",
                Rating.TABLE_NAME, "평점 후기"));
    }

    @Test
    @DisplayName("관리자 조치 알림의 대상 이름도 엔티티 테이블 이름과 맞는다")
    void 관리자_조치_대상_이름() {
        assertThat(LookupNotificationListener.MEMES).isEqualTo(Meme.TABLE_NAME);
        assertThat(LookupNotificationListener.INTERPRETATIONS).isEqualTo(MemeInterpretation.TABLE_NAME);
        assertThat(LookupNotificationListener.COMMENTS).isEqualTo(MemeComment.TABLE_NAME);
    }
}
