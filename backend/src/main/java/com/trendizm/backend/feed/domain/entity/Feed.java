package com.trendizm.backend.feed.domain.entity;

import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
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
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

/**
 * feeds 테이블. 트렌드 피드의 영상 하나. 관리자 피드 수집(POST /api/admin/feeds)이 순위 링크의 영상을 분석해 만든다.
 * 같은 플랫폼의 같은 영상(platform, externalId)은 한 번만 저장한다(중복 수집 방지).
 * 임베드 주소는 저장하지 않고 platform과 externalId로 만든다.
 * 영상의 요소(클러스터)는 feed_clusters로 이어진다(FeedCluster).
 * 목록은 (status, sortPublishedAt, id) 인덱스로 게시일 최신순으로 읽는다(idx_feeds_status_sort). format은 인덱스에 넣지 않는다.
 * 넣으면 형식을 모두 보는 기본 목록(format in (LONG, SHORT))이 인덱스 순서를 못 써서 피드 전체를 정렬한다
 * (PostgreSQL 17, 피드 20만 건 확인). 한 형식만 볼 때는 인덱스 순서대로 읽으며 형식을 거른다.
 */
@Entity
@Table(name = "feeds",
        uniqueConstraints = @UniqueConstraint(name = "uk_feeds_platform_external_id",
                columnNames = {"platform", "external_id"}),
        indexes = @Index(name = "idx_feeds_status_sort", columnList = "status, sort_published_at, id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Feed {

    /** 게시일을 모르는 피드의 정렬용 게시일(sortPublishedAt). 모든 게시일보다 일러서 목록 맨 뒤로 간다 */
    public static final LocalDateTime UNKNOWN_PUBLISHED_AT = LocalDateTime.of(1970, 1, 1, 0, 0);

    /** 영상 ID 최대 길이 (칼럼 varchar(64)) */
    public static final int EXTERNAL_ID_MAX_LENGTH = 64;

    /** 제목 최대 길이 (칼럼 varchar(255)) */
    public static final int TITLE_MAX_LENGTH = 255;

    /** 게시자 이름 최대 길이 (칼럼 varchar(100)) */
    public static final int PROFILE_NAME_MAX_LENGTH = 100;

    /** 썸네일 파일명 최대 길이 (칼럼 varchar(500)) */
    public static final int THUMBNAIL_MAX_LENGTH = 500;

    /** 원본 주소 최대 길이 (칼럼 varchar(500)) */
    public static final int URL_MAX_LENGTH = 500;

    /**
     * 제목·게시자 이름에서 지우는 제어 문자. 줄바꿈과 탭은 공백으로 바꾼다(WHITESPACE).
     * PostgreSQL은 NULL 문자(U+0000)를 varchar에 저장하지 못해서 그대로 저장하면 500이 난다(H2는 받아 줘서 테스트로는 안 보인다).
     */
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\t\\n\\r]]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\t\\n\\r]+");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FeedPlatform platform;

    /** 플랫폼의 영상 ID. 예: YouTube 영상 ID, Instagram shortcode, X·TikTok 게시물 번호 */
    @Column(nullable = false, length = EXTERNAL_ID_MAX_LENGTH)
    private String externalId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FeedFormat format;

    /** 영상 제목(YouTube 제목, 다른 플랫폼은 게시물 글의 첫 줄). 제어 문자를 지우고 줄바꿈은 공백으로, 255자를 넘으면 자른다 */
    @Column(nullable = false, length = TITLE_MAX_LENGTH)
    private String title;

    /** 게시자 이름(YouTube 채널명, 다른 플랫폼은 계정 이름). 모르면 null */
    @Column(length = PROFILE_NAME_MAX_LENGTH)
    private String profileName;

    /**
     * 썸네일 파일명(FeedThumbnailFilename). 파일은 업로드 이미지 폴더의 feeds에 있고, 주소(/images/feeds/{파일명})는
     * 응답(FeedResponse)이 만든다. 없으면 null
     */
    @Column(length = THUMBNAIL_MAX_LENGTH)
    private String thumbnail;

    /** 원본 주소. 수집 대상이었던 순위 링크의 주소 */
    @Column(nullable = false, length = URL_MAX_LENGTH)
    private String sourceUrl;

    /** 재생 길이(초). 모르면 null */
    private Integer durationSeconds;

    /** 조회수(수집 시점). 모르면 null */
    private Long viewCount;

    /** 게시일(한국 시각). 모르면 null */
    private LocalDateTime publishedAt;

    /**
     * 목록 정렬용 게시일. publishedAt과 같고, 모르면 UNKNOWN_PUBLISHED_AT이다. NULL이 없어 정렬과 커서 비교에 인덱스를 쓸 수 있다
     * (coalesce(publishedAt, …)로 정렬하면 인덱스를 못 써서 페이지마다 피드 전체를 정렬한다)
     */
    @Column(nullable = false)
    private LocalDateTime sortPublishedAt;

    /** 공개 상태. 기본값(DEFAULT 'PUBLIC')은 DB에서 직접 넣는 행을 위해 둔다 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @ColumnDefault("'PUBLIC'")
    private FeedStatus status;

    private Feed(FeedPlatform platform, String externalId, FeedFormat format, String title, String profileName,
                 String thumbnail, String sourceUrl, Integer durationSeconds, Long viewCount,
                 LocalDateTime publishedAt) {
        this.platform = Objects.requireNonNull(platform, "platform");
        this.externalId = requireLength(Objects.requireNonNull(externalId, "externalId").strip(),
                EXTERNAL_ID_MAX_LENGTH, "externalId");
        if (this.externalId.isEmpty()) {
            throw new IllegalArgumentException("externalId가 비어 있습니다.");
        }
        this.format = Objects.requireNonNull(format, "format");
        this.title = normalize(title, TITLE_MAX_LENGTH);
        if (this.title == null) {
            throw new IllegalArgumentException("title이 비어 있습니다.");
        }
        this.profileName = normalize(profileName, PROFILE_NAME_MAX_LENGTH);
        this.thumbnail = thumbnail == null ? null : requireFilename(thumbnail);
        this.sourceUrl = requireLength(Objects.requireNonNull(sourceUrl, "sourceUrl"), URL_MAX_LENGTH, "sourceUrl");
        if (durationSeconds != null && durationSeconds < 0) {
            throw new IllegalArgumentException("durationSeconds는 0 이상이어야 합니다: " + durationSeconds);
        }
        this.durationSeconds = durationSeconds;
        if (viewCount != null && viewCount < 0) {
            throw new IllegalArgumentException("viewCount는 0 이상이어야 합니다: " + viewCount);
        }
        this.viewCount = viewCount;
        this.publishedAt = publishedAt;
        this.sortPublishedAt = publishedAt == null ? UNKNOWN_PUBLISHED_AT : publishedAt;
        this.status = FeedStatus.PUBLIC;
    }

    /**
     * 공개 상태(PUBLIC)로 만든다. 값이 칼럼보다 길거나 비어 있으면 IllegalArgumentException이다.
     * 제목과 게시자 이름은 다듬어 저장한다(normalize). 제목은 다듬은 뒤 비어 있으면 IllegalArgumentException.
     * thumbnail은 파일명만 받는다(requireFilename)
     */
    public static Feed create(FeedPlatform platform, String externalId, FeedFormat format, String title,
                              String profileName, String thumbnail, String sourceUrl, Integer durationSeconds,
                              Long viewCount, LocalDateTime publishedAt) {
        return new Feed(platform, externalId, format, title, profileName, thumbnail, sourceUrl, durationSeconds,
                viewCount, publishedAt);
    }

    /** 숨긴다(HIDDEN). 목록에 나오지 않고 클릭도 세지 않는다. 이미 숨겼으면 그대로다 */
    public void hide() {
        this.status = FeedStatus.HIDDEN;
    }

    /** 숨김을 푼다(PUBLIC). 이미 공개면 그대로다 */
    public void show() {
        this.status = FeedStatus.PUBLIC;
    }

    public boolean isHidden() {
        return status == FeedStatus.HIDDEN;
    }

    /** 주소나 경로(/, \가 들어감)를 넣으면 응답 주소가 틀어지므로 받지 않는다. 비었거나 길면 IllegalArgumentException */
    private static String requireFilename(String thumbnail) {
        if (thumbnail.isBlank() || thumbnail.contains("/") || thumbnail.contains("\\")) {
            throw new IllegalArgumentException("thumbnail은 파일명이어야 합니다: " + thumbnail);
        }
        return requireLength(thumbnail, THUMBNAIL_MAX_LENGTH, "thumbnail");
    }

    private static String requireLength(String value, int maxLength, String name) {
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(name + "은 " + maxLength + "자까지 저장할 수 있습니다.");
        }
        return value;
    }

    /**
     * 제어 문자를 지우고 줄바꿈·탭은 공백 하나로 바꾼 뒤 앞뒤 공백을 지운다. 비어 있으면 null, maxLength자를 넘으면 앞 maxLength자만 남긴다.
     * 글자 수는 DB(varchar)처럼 코드 포인트로 센다. 이모지처럼 자바 문자 2개인 글자가 중간에서 잘리지 않는다.
     */
    static String normalize(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        String cleaned = WHITESPACE.matcher(CONTROL.matcher(text).replaceAll("")).replaceAll(" ").strip();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.codePointCount(0, cleaned.length()) <= maxLength) {
            return cleaned;
        }
        return cleaned.substring(0, cleaned.offsetByCodePoints(0, maxLength)).strip();
    }
}
