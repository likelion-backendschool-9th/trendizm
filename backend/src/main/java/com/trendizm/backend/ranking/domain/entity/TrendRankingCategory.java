package com.trendizm.backend.ranking.domain.entity;

import com.trendizm.backend.ranking.domain.enums.Platform;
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

/**
 * trend_ranking_categories 테이블. 트렌드 순위 카테고리. 카테고리는 플랫폼마다 따로 있다.
 * slug는 화면 주소(frontend/app/ranking/[platform]/[category])의 category 자리에 쓴다.
 * 순위 CSV 업로드는 CSV의 platform과 category 값(한글 이름)으로 찾는다(platform, title).
 * slug·title은 같은 플랫폼 안에서만 겹치지 않는다. 플랫폼이 다르면 같은 slug·title을 쓸 수 있다(예: instagram·tiktok의 challenge).
 * 미분류(slug uncategorized)는 저장은 하지만 조회 응답(카테고리 목록·순위)에는 넣지 않는다.
 * 카테고리 탭은 sort_order 순(작은 번호가 앞)이고, sort_order가 없는 것은 그 뒤에 id 순이다. 관리자 탭의 미분류는 늘 맨 뒤다.
 */
@Entity
@Table(name = "trend_ranking_categories", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"platform", "slug"}),
        @UniqueConstraint(columnNames = {"platform", "title"})})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendRankingCategory {

    /** 조회 응답에서 빼는 미분류 카테고리의 slug */
    public static final String UNCATEGORIZED_SLUG = "uncategorized";

    /** 새로 만드는 미분류 카테고리의 이름. 수집 파이프라인이 CSV의 category에 쓰는 값과 같아야 그 줄이 미분류로 들어간다 */
    public static final String UNCATEGORIZED_TITLE = "미분류";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 이 카테고리가 속한 플랫폼 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Platform platform;

    /** 플랫폼 안에서 보이는 순서(작은 번호가 앞). 없으면(null) 번호가 있는 것 뒤에 id 순으로 온다 */
    @Column(name = "sort_order")
    private Integer sortOrder;

    /** URL용 이름. 예: challenge, meme, trend, slang, food, pet, sports, travel, uncategorized */
    @Column(nullable = false, length = 30)
    private String slug;

    /** 표시 이름. CSV의 category 값과 같다. 예: 챌린지, 밈, 미분류 */
    @Column(nullable = false)
    private String title;

    private TrendRankingCategory(Platform platform, String slug, String title) {
        this.platform = Objects.requireNonNull(platform, "platform");
        this.slug = Objects.requireNonNull(slug, "slug");
        this.title = Objects.requireNonNull(title, "title");
    }

    public static TrendRankingCategory create(Platform platform, String slug, String title) {
        return new TrendRankingCategory(platform, slug, title);
    }

    /** 그 플랫폼의 미분류 카테고리. 순서 번호는 없다(관리자 탭에서 늘 맨 뒤다) */
    public static TrendRankingCategory createUncategorized(Platform platform) {
        return new TrendRankingCategory(platform, UNCATEGORIZED_SLUG, UNCATEGORIZED_TITLE);
    }

    /**
     * 주소 이름(slug)과 표시 이름(title)을 바꾼다.
     * slug를 바꾸면 예전 화면 주소(/ranking/{platform}/{예전 slug})는 404가 되고,
     * title을 바꾸면 예전 이름으로 된 CSV 줄은 이 카테고리에 들어가지 않는다
     */
    public void rename(String slug, String title) {
        this.slug = Objects.requireNonNull(slug, "slug");
        this.title = Objects.requireNonNull(title, "title");
    }

    /** 보이는 순서를 바꾼다. null이면 번호가 있는 것 뒤에 id 순으로 온다 */
    public void changeSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    /** 미분류면 true. 조회 응답에서 뺀다 */
    public boolean isUncategorized() {
        return UNCATEGORIZED_SLUG.equals(slug);
    }
}
