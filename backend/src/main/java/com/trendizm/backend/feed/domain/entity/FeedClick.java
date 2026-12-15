package com.trendizm.backend.feed.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * feed_clicks 테이블. 회원이 누른 피드. 회원·피드마다 한 줄이다.
 * 누를 때마다 바로 쓰지 않는다. 클릭은 먼저 Redis에 모았다가, 5분 동안 클릭이 없거나 피드 페이지에 새로 들어오면 한 번에 반영하고
 * user_clusters를 다시 계산한다(FeedClickServiceImpl). 회원과 피드는 엔티티를 참조하지 않고 id만 저장한다.
 * - id: UUID v7(앞 48비트가 밀리초 시각이라 만든 순서대로 정렬된다). 그 피드의 클릭을 처음 반영할 때 만든다
 * - lastClickedAt: 마지막으로 누른 시각(서버가 클릭 요청을 받은 시각)
 * - clickCount: 누른 횟수. 같은 피드를 2초 안에 다시 누르면 세지 않는다
 * 마지막으로 누른 지 90일이 지난 줄은 지우고, 탈퇴 회원을 익명화할 때 그 회원의 줄을 모두 지운다(FeedClickServiceImpl).
 */
@Entity
@Table(name = "feed_clicks",
        uniqueConstraints = @UniqueConstraint(name = "uk_feed_clicks_user_feed", columnNames = {"user_id", "feed_id"}),
        indexes = {
                @Index(name = "idx_feed_clicks_user_clicked", columnList = "user_id, last_clicked_at"),
                @Index(name = "idx_feed_clicks_clicked", columnList = "last_clicked_at")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedClick {

    @Id
    private UUID id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long feedId;

    @Column(nullable = false)
    private LocalDateTime lastClickedAt;

    @Column(nullable = false)
    private Integer clickCount;

    private FeedClick(UUID id, Long userId, Long feedId, int clickCount, LocalDateTime lastClickedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.feedId = Objects.requireNonNull(feedId, "feedId");
        this.lastClickedAt = Objects.requireNonNull(lastClickedAt, "lastClickedAt");
        this.clickCount = checkCount(clickCount);
    }

    /** id는 createdAt(처음 반영하는 시각)으로 만든 UUID v7이다. clickCount가 1 미만이면 IllegalArgumentException */
    public static FeedClick create(Long userId, Long feedId, int clickCount, LocalDateTime lastClickedAt,
                                   Instant createdAt) {
        return new FeedClick(timeOrderedId(createdAt), userId, feedId, clickCount, lastClickedAt);
    }

    /** 새로 모은 클릭을 더한다. 마지막으로 누른 시각은 더 늦은 쪽으로 둔다 */
    public void addClicks(int count, LocalDateTime clickedAt) {
        this.clickCount = Math.addExact(this.clickCount, checkCount(count));
        if (clickedAt.isAfter(this.lastClickedAt)) {
            this.lastClickedAt = clickedAt;
        }
    }

    private static int checkCount(int count) {
        if (count < 1) {
            throw new IllegalArgumentException("클릭 수는 1 이상이어야 합니다: " + count);
        }
        return count;
    }

    /**
     * UUID v7(RFC 9562): 앞 48비트 Unix 밀리초, 4비트 버전(7), 12비트 난수, 2비트 변형(10), 62비트 난수.
     * 식별용이라 보안 난수는 쓰지 않는다
     */
    static UUID timeOrderedId(Instant time) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long mostSignificant = (time.toEpochMilli() << 16) | 0x7000L | (random.nextLong() & 0x0FFFL);
        long leastSignificant = (random.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(mostSignificant, leastSignificant);
    }
}
