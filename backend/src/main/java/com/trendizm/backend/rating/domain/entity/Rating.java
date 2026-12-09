package com.trendizm.backend.rating.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.rating.domain.enums.RatingStatus;
import com.trendizm.backend.rating.domain.enums.Sentiment;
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
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;

/**
 * ratings 테이블. 콘텐츠에 남긴 후기(호/불호 + 별점 + 제목 + 본문). 한 회원은 콘텐츠당 후기를 하나만 쓴다.
 * API 경로에서는 "review"라고 부른다.
 * 관리자가 숨기면 status가 HIDDEN이 되고, 목록·집계에서 빠진다. 바뀐 칼럼만 저장해서(@DynamicUpdate),
 * 작성자가 수정하는 동안 관리자가 숨겨도 수정이 숨김을 되돌리지 않는다.
 */
@Entity
@DynamicUpdate
@Table(name = Rating.TABLE_NAME,
        uniqueConstraints = @UniqueConstraint(columnNames = {"content_id", "user_id"}),
        // 공개 후기의 호/불호별 목록·개수와 평균 별점을 인덱스만으로 구할 수 있도록 score까지 넣는다
        indexes = {
                @Index(columnList = "content_id, status, sentiment, score"),
                // 회원별 후기 수(관리자 회원 관리)
                @Index(columnList = "user_id")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Rating extends BaseTimeEntity {

    /** 테이블 이름. 신고(accuses.target)에 후기 대상으로 저장한다 */
    public static final String TABLE_NAME = "ratings";

    public static final int MIN_SCORE = 1;
    public static final int MAX_SCORE = 5;

    /** warning 칼럼 길이 */
    public static final int MAX_WARNING_LENGTH = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long contentId;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Sentiment sentiment;

    /** 별점 1~5 */
    @Column(nullable = false)
    private int score;

    /** 한줄 제목 */
    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    /** 몇 회까지 봤는지. 해당 없으면 null */
    private Integer progress;

    /**
     * 작성자가 후기 내용을 가릴 때 보여 줄 경고문. 예: "12화 결말 포함". null이면 가리지 않는다.
     * 모든 카테고리에서 쓴다. 화면은 본문을 흐리게 가리고 이 경고문과 "눌러서 보기"를 보여 준다
     */
    @Column(length = MAX_WARNING_LENGTH)
    private String warning;

    /**
     * 노출 상태. 기본값(DEFAULT 'PUBLIC')은 이미 후기가 있는 DB에 칼럼을 추가할 때 기존 행을 채우려고 둔다.
     * 바꿀 때는 RatingRepository.updateStatus를 쓴다(변경 감지로 바꾸면 updated_at도 바뀌어 작성자가 수정한 것처럼 보인다)
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @ColumnDefault("'PUBLIC'")
    private RatingStatus status;

    private Rating(Long contentId, Long userId, Sentiment sentiment, int score, String title, String body,
                   Integer progress, String warning) {
        this.contentId = Objects.requireNonNull(contentId, "contentId");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.status = RatingStatus.PUBLIC;
        apply(sentiment, score, title, body, progress, warning);
    }

    /**
     * 별점이 1~5가 아니거나 progress가 음수거나 경고문이 50자를 넘으면 IllegalArgumentException.
     * 경고문은 앞뒤 공백을 지우고, 보이는 글자가 없으면 null(가리지 않음)로 둔다
     */
    public static Rating create(Long contentId, Long userId, Sentiment sentiment, int score, String title,
                                String body, Integer progress, String warning) {
        return new Rating(contentId, userId, sentiment, score, title, body, progress, warning);
    }

    /** 후기 수정. 검사는 create와 같다 */
    public void update(Sentiment sentiment, int score, String title, String body, Integer progress,
                       String warning) {
        apply(sentiment, score, title, body, progress, warning);
    }

    /** 앞뒤 공백을 지운다. 보이는 글자가 없으면(TextPattern.HAS_VISIBLE 기준) null */
    public static String normalizeWarning(String warning) {
        if (warning == null || !warning.matches(TextPattern.HAS_VISIBLE)) {
            return null;
        }
        return warning.strip();
    }

    public boolean isPublic() {
        return status == RatingStatus.PUBLIC;
    }

    /** 작성자가 경고문을 달아 내용을 가린 후기인지. 관리자 숨김(신고 처리)과는 다르다 */
    public boolean hasWarning() {
        return warning != null;
    }

    private void apply(Sentiment sentiment, int score, String title, String body, Integer progress,
                       String warning) {
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException("별점은 1~5여야 합니다. score=" + score);
        }
        if (progress != null && progress < 0) {
            throw new IllegalArgumentException("progress는 0 이상이어야 합니다. progress=" + progress);
        }
        this.sentiment = Objects.requireNonNull(sentiment, "sentiment");
        this.score = score;
        this.title = Objects.requireNonNull(title, "title");
        this.body = Objects.requireNonNull(body, "body");
        this.progress = progress;
        String normalized = normalizeWarning(warning);
        if (normalized != null && normalized.length() > MAX_WARNING_LENGTH) {
            throw new IllegalArgumentException("경고문은 50자 이하여야 합니다. length=" + normalized.length());
        }
        this.warning = normalized;
    }
}
