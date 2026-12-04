package com.trendizm.backend.ranking.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * trend_ranking_links 테이블. 순위 키워드의 관련 링크(영상·게시물 등).
 * 조회 API는 순위마다 링크를 전부 sortOrder 순으로 주고, 한 번에 몇 개씩 보여 줄지(더보기)는 화면에서 정한다.
 * 순위(trend_rankings)는 엔티티를 참조하지 않고 id만 저장한다.
 */
@Entity
@Table(name = "trend_ranking_links", indexes = @Index(columnList = "ranking_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendRankingLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long rankingId;

    /** 제목 최대 길이 (칼럼 varchar(255)) */
    public static final int TITLE_MAX_LENGTH = 255;

    /** 주소 최대 길이 (칼럼 varchar(500)) */
    public static final int URL_MAX_LENGTH = 500;

    /** 설명 최대 길이 (칼럼 varchar(500)) */
    public static final int DESCRIPTION_MAX_LENGTH = 500;

    /**
     * 썸네일 칼럼 최대 길이 (칼럼 varchar(2084)). 2084는 브라우저가 다루는 주소 길이의 관례적인 상한이다.
     * 지금은 저장한 파일명(200바이트 이하)을 넣지만, 예전에 넣은 Instagram 이미지 주소(최대 585자)가 남아 있어 길이를 그대로 둔다.
     */
    public static final int THUMBNAIL_MAX_LENGTH = 2084;

    /**
     * 제목·설명에서 지우는 제어 문자. 줄바꿈과 탭은 남긴다. PostgreSQL은 NULL 문자(U+0000)를 varchar에 저장하지 못해서
     * 그대로 저장하면 500이 난다(H2는 받아 줘서 테스트로는 안 보인다).
     */
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\t\\n\\r]]");

    /** 게시물 제목(캡션 등). 제어 문자를 지운다. 255자를 넘으면 잘라서 저장하고, 비어 있으면 null */
    @Column(length = TITLE_MAX_LENGTH)
    private String title;

    @Column(nullable = false, length = URL_MAX_LENGTH)
    private String url;

    /**
     * 썸네일 파일명. 업로드 이미지 폴더의 thumbs에 저장한 파일이고, 주소는 /images/thumbs/{파일명}(RankingLinkResponse).
     * 예: 20261204-020000-instagram-food-두쫀쿠-01.jpg. 아직 받지 않았거나 받지 못했으면 null.
     * 예전에 넣은 데이터에는 파일명 대신 이미지 주소(https://...)가 들어 있을 수 있다
     */
    @Column(length = THUMBNAIL_MAX_LENGTH)
    private String thumbnail;

    /**
     * 게시물 설명. 순위 CSV의 related_posts_description에서 온다(Instagram은 검색 결과 제목 아래 글).
     * 제목처럼 제어 문자를 지우고, 500자를 넘으면 잘라서 저장하고, 비어 있으면 null
     */
    @Column(length = DESCRIPTION_MAX_LENGTH)
    private String description;

    /** 게시일(한국 시각). 화면에 보여 주는 날짜. 순위 CSV의 related_posts_published_at에서 오고, 모르면 null */
    private LocalDateTime publishedAt;

    /** 표시 순서 (0부터) */
    @Column(nullable = false)
    private int sortOrder;

    private TrendRankingLink(Long rankingId, String title, String url, String thumbnail, String description,
                             LocalDateTime publishedAt, int sortOrder) {
        this.rankingId = Objects.requireNonNull(rankingId, "rankingId");
        this.title = normalizeTitle(title);
        this.url = Objects.requireNonNull(url, "url");
        this.thumbnail = thumbnail;
        this.description = normalize(description, DESCRIPTION_MAX_LENGTH);
        this.publishedAt = publishedAt;
        this.sortOrder = sortOrder;
    }

    public static TrendRankingLink create(Long rankingId, String title, String url, String thumbnail,
                                          String description, LocalDateTime publishedAt, int sortOrder) {
        return new TrendRankingLink(rankingId, title, url, thumbnail, description, publishedAt, sortOrder);
    }

    /**
     * 제목과 주소를 바꾼다(관리자 편집). 제목은 만들 때와 같이 다듬는다(normalizeTitle).
     * 주소가 URL_MAX_LENGTH자를 넘으면 IllegalArgumentException. 주소 형식은 요청 DTO가 검사한다.
     * 주소가 바뀌면 thumbnail을 비운다. 예전 게시물에서 받은 썸네일이라, 남겨 두면 썸네일 받아오기가 파일이 있다며 건너뛴다.
     * 예전 파일은 지우지 않는다(직접 올리기가 예전 파일을 남기는 것과 같다)
     */
    public void edit(String title, String url) {
        Objects.requireNonNull(url, "url");
        if (url.length() > URL_MAX_LENGTH) {
            throw new IllegalArgumentException("url은 " + URL_MAX_LENGTH + "자까지 저장할 수 있습니다.");
        }
        if (!url.equals(this.url)) {
            this.thumbnail = null;
        }
        this.title = normalizeTitle(title);
        this.url = url;
    }

    /** 순위 안의 표시 순서(0부터)를 바꾼다 */
    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    /**
     * 썸네일 파일명을 바꾼다. 관리자 썸네일 갱신(POST /api/admin/rankings/snapshots-ranked)과
     * 직접 올리기(PUT /api/admin/rankings/links/{linkId}/thumbnail)가 부른다. 지우기(DELETE 같은 주소)는 null을 준다.
     * THUMBNAIL_MAX_LENGTH자를 넘으면 IllegalArgumentException (PostgreSQL은 칼럼보다 긴 값을 저장하지 못한다)
     */
    public void changeThumbnail(String thumbnail) {
        if (thumbnail != null && thumbnail.length() > THUMBNAIL_MAX_LENGTH) {
            throw new IllegalArgumentException("thumbnail은 " + THUMBNAIL_MAX_LENGTH + "자까지 저장할 수 있습니다.");
        }
        this.thumbnail = thumbnail;
    }

    /** 제목을 다듬는다(normalize, 255자) */
    static String normalizeTitle(String title) {
        return normalize(title, TITLE_MAX_LENGTH);
    }

    /**
     * 제어 문자와 앞뒤 공백을 지우고, 비어 있으면 null, maxLength자를 넘으면 앞 maxLength자만 남긴다.
     * 글자 수는 DB(varchar)처럼 코드 포인트로 센다. 이모지처럼 자바 문자 2개인 글자가 중간에서 잘리지 않는다.
     */
    static String normalize(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        String stripped = CONTROL.matcher(text).replaceAll("").strip();
        if (stripped.isEmpty()) {
            return null;
        }
        if (stripped.codePointCount(0, stripped.length()) <= maxLength) {
            return stripped;
        }
        return stripped.substring(0, stripped.offsetByCodePoints(0, maxLength));
    }
}
