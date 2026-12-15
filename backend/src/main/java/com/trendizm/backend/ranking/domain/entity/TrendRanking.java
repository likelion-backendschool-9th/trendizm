package com.trendizm.backend.ranking.domain.entity;

import com.trendizm.backend.ranking.domain.enums.Platform;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * trend_rankings 테이블. 플랫폼·카테고리별 트렌드 순위 키워드 하나.
 * 한 번 수집한 순위들은 collectedAt이 같은 값이고, 이 값끼리 한 스냅샷이다. 한 스냅샷 안에서 순위(rank)는 겹치지 않는다.
 * 카테고리(trend_ranking_categories)는 엔티티를 참조하지 않고 id만 저장한다.
 * 시각은 시간대 없는 한국 시각(COLLECTED_AT_ZONE)이다. 수집 파이프라인이 CSV에 한국 시각으로 적는다.
 */
@Entity
@Table(name = "trend_rankings",
        indexes = @Index(columnList = "platform, category_id, collected_at"),
        uniqueConstraints = @UniqueConstraint(columnNames = {"platform", "category_id", "collected_at", "rank"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendRanking {

    /** startedAt·collectedAt의 시간대. 서버가 수집 시각을 정할 때(관리자가 만든 새 수집분) 이 시간대의 지금 시각을 쓴다 */
    public static final ZoneId COLLECTED_AT_ZONE = ZoneId.of("Asia/Seoul");

    /**
     * 화면에 보이는 마지막 순위. 공개 조회(GET /api/rankings)·썸네일 받아오기·관리자 편집판은 순위 번호가 1~10인 것만 본다.
     * 앞에서 10개가 아니라 번호로 본다. 편집판에서 맨 아래쪽을 비워 두고 저장하면 그 번호가 빈 채로 남고(예: 1~9위, 11위),
     * 11위 밖은 10위 안으로 들어오지 않는다
     */
    public static final int MAX_SHOWN_RANK = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long categoryId;

    /** DB에는 상수 이름(소문자 slug)이 그대로 들어간다. 예: youtube */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Platform platform;

    @Column(nullable = false)
    private int rank;

    /** 순위 키워드 */
    @Column(nullable = false)
    private String keyword;

    /** 집계 기간의 시작. collectedAt과의 차이로 며칠 동안의 순위인지(예: 최근 7일, 14일) 판단한다. 없을 수 있다 */
    private LocalDateTime startedAt;

    /** 수집을 마친 시각. 같은 값끼리 한 스냅샷이다 */
    @Column(nullable = false)
    private LocalDateTime collectedAt;

    private TrendRanking(Long categoryId, Platform platform, int rank, String keyword,
                         LocalDateTime startedAt, LocalDateTime collectedAt) {
        this.categoryId = Objects.requireNonNull(categoryId, "categoryId");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.rank = rank;
        this.keyword = Objects.requireNonNull(keyword, "keyword");
        this.startedAt = startedAt == null ? null : startedAt.truncatedTo(ChronoUnit.MICROS);
        this.collectedAt = Objects.requireNonNull(collectedAt, "collectedAt").truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * 같은 스냅샷의 순위는 모두 같은 startedAt·collectedAt으로 만든다.
     * 두 시각은 마이크로초까지만 남긴다. DB(timestamp)는 마이크로초까지 저장하므로, 나노초가 남아 있으면
     * 저장할 때 쓴 값으로 그 스냅샷을 다시 찾지 못한다 (global.config.JpaAuditingConfig와 같은 이유).
     */
    public static TrendRanking create(Long categoryId, Platform platform, int rank, String keyword,
                                      LocalDateTime startedAt, LocalDateTime collectedAt) {
        return new TrendRanking(categoryId, platform, rank, keyword, startedAt, collectedAt);
    }

    /**
     * 순위를 바꾼다. 관리자 편집판 저장(RankingEditServiceImpl.saveBoard)이 부른다.
     * 한 스냅샷 안에서 순위는 겹치면 안 되고(UNIQUE) 문장마다 검사돼서, 순위를 서로 바꿀 때는 잠시 음수로 바꿨다가 바꾼다
     */
    public void changeRank(int rank) {
        this.rank = rank;
    }

    public void changeKeyword(String keyword) {
        this.keyword = Objects.requireNonNull(keyword, "keyword");
    }
}
