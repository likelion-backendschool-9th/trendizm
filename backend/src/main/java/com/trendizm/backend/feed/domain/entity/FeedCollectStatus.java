package com.trendizm.backend.feed.domain.entity;

import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

/**
 * feed_collect_statuses 테이블. 플랫폼별 피드 수집 설정(한 번에 받는 개수, 정렬 기준, 하루 수집 횟수, 수집 여부).
 * 플랫폼마다 한 줄만 둔다(platform unique). 같은 플랫폼 설정이 두 줄이면 어느 쪽을 따를지 모호해진다.
 * 아직 수집에 쓰지 않는다. 지금 피드 수집(POST /api/admin/feeds)은 이 설정과 상관없이 아직 피드에 없는 순위 링크를 모두 보낸다.
 */
@Entity
@Table(name = "feed_collect_statuses",
        uniqueConstraints = @UniqueConstraint(name = "uk_feed_collect_statuses_platform", columnNames = "platform"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedCollectStatus {

    /** 정렬 기준 최대 길이 (칼럼 varchar(100)) */
    public static final int SORT_ORDER_MAX_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FeedPlatform platform;

    /** 한 번 수집할 때 받아오는 개수 */
    private Integer count;

    /** 수집할 때 어떤 기준으로 정렬한 목록을 받아올지. 값은 아직 정하지 않았다 */
    @Column(length = SORT_ORDER_MAX_LENGTH)
    private String sortOrder;

    /** 24시간 동안 몇 번에 나눠 수집할지. 2면 12시간에 한 번 수집한다 */
    private Integer times;

    /** 수집 여부. true면 times에 맞춰 회차마다 한 번씩 수집하고, false면 수집하지 않는다 */
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean status;

    private FeedCollectStatus(FeedPlatform platform, Integer count, String sortOrder, Integer times, boolean status) {
        this.platform = Objects.requireNonNull(platform, "platform");
        applySettings(count, sortOrder, times);
        this.status = status;
    }

    /** count·times는 비워 두거나 1 이상, sortOrder는 100자 이하여야 한다. 아니면 IllegalArgumentException */
    public static FeedCollectStatus create(FeedPlatform platform, Integer count, String sortOrder, Integer times,
            boolean status) {
        return new FeedCollectStatus(platform, count, sortOrder, times, status);
    }

    /** 수집 여부를 바꾼다. true면 수집하고 false면 수집하지 않는다 */
    public void changeStatus(boolean status) {
        this.status = status;
    }

    /**
     * 수집 설정(count, sortOrder, times)을 받은 값으로 한꺼번에 바꾼다. null이면 그 설정을 비운다.
     * 값 규칙은 create와 같고, 어긋나면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다. 수집 여부(status)는 그대로다
     */
    public void updateSettings(Integer count, String sortOrder, Integer times) {
        applySettings(count, sortOrder, times);
    }

    private void applySettings(Integer count, String sortOrder, Integer times) {
        requirePositiveOrNull(count, "count");
        requirePositiveOrNull(times, "times");
        if (sortOrder != null && sortOrder.length() > SORT_ORDER_MAX_LENGTH) {
            throw new IllegalArgumentException("sortOrder가 " + SORT_ORDER_MAX_LENGTH + "자를 넘습니다.");
        }
        this.count = count;
        this.sortOrder = sortOrder;
        this.times = times;
    }

    private static void requirePositiveOrNull(Integer value, String name) {
        if (value != null && value < 1) {
            throw new IllegalArgumentException(name + "는 1 이상이어야 합니다: " + value);
        }
    }
}
