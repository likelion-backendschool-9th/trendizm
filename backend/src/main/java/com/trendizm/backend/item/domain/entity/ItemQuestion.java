package com.trendizm.backend.item.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemQuestionStatus;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * item_questions 테이블. 트렌드 아이템 질문 글.
 * 대분류(category)는 소분류에서 정해지므로 create()에서 소분류로 채운다.
 * 관리자가 숨기면 status가 HIDDEN이 되고, 일반 조회(목록·상세·댓글·추천)에서 보이지 않는다.
 * 바뀐 칼럼만 저장해서(@DynamicUpdate), 숨길 때 그사이 오른 조회수를 예전 값으로 되돌리지 않는다.
 */
@Entity
@Table(name = ItemQuestion.TABLE_NAME, indexes = {
        @Index(columnList = "category, subcategory"),
        // 회원별 질문 글 수(관리자 회원 관리)
        @Index(columnList = "user_id")
})
@DynamicUpdate
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItemQuestion extends BaseTimeEntity {

    /** 테이블 이름. 신고(accuses.target)에 질문 글 대상으로 저장한다 */
    public static final String TABLE_NAME = "item_questions";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 질문한 회원 id (users 테이블은 id 값만 저장한다) */
    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ItemCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ItemSubcategory subcategory;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ItemQuestionStatus status;

    /**
     * 조회수. 엔티티로 바꾸지 않고 ItemQuestionRepository.increaseViewCount로만 올린다(로그인한 회원은 24시간에 한 번).
     * 이미 있는 행이 있는 DB(ddl-auto: update)에도 칼럼이 추가되도록 DDL 기본값을 0으로 둔다.
     */
    @ColumnDefault("0")
    @Column(nullable = false)
    private int viewCount;

    /** 질문자가 찾는 조건(선택). 질문 등록 때 적고, 비우면 null이다 */
    @Column(length = CONDITION_MAX_LENGTH)
    private String wantedStyle;

    @Column(length = CONDITION_MAX_LENGTH)
    private String wantedColor;

    @Column(length = CONDITION_MAX_LENGTH)
    private String wantedFeel;

    @Column(length = CONDITION_MAX_LENGTH)
    private String wantedMaterial;

    /** 질문자가 해결됐다고 표시한 시각. null이면 아직 해결되지 않았다(질문자가 다시 풀 수 있다) */
    private LocalDateTime solvedAt;

    /** 찾는 조건 한 칸의 최대 글자 수 */
    public static final int CONDITION_MAX_LENGTH = 30;

    private ItemQuestion(Long userId, ItemSubcategory subcategory, String title, String content,
                         String wantedStyle, String wantedColor, String wantedFeel, String wantedMaterial) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.subcategory = Objects.requireNonNull(subcategory, "subcategory");
        this.category = subcategory.getCategory();
        this.title = Objects.requireNonNull(title, "title");
        this.content = Objects.requireNonNull(content, "content");
        this.status = ItemQuestionStatus.PUBLIC;
        this.wantedStyle = blankToNull(wantedStyle);
        this.wantedColor = blankToNull(wantedColor);
        this.wantedFeel = blankToNull(wantedFeel);
        this.wantedMaterial = blankToNull(wantedMaterial);
    }

    public static ItemQuestion create(Long userId, ItemSubcategory subcategory, String title, String content) {
        return create(userId, subcategory, title, content, null, null, null, null);
    }

    /** 찾는 조건(스타일·색상·느낌·재질)을 함께 적는다. 빈 칸은 null로 둔다 */
    public static ItemQuestion create(Long userId, ItemSubcategory subcategory, String title, String content,
                                      String wantedStyle, String wantedColor, String wantedFeel, String wantedMaterial) {
        return new ItemQuestion(userId, subcategory, title, content,
                wantedStyle, wantedColor, wantedFeel, wantedMaterial);
    }

    /** 눈에 보이는 글자가 없으면(공백·NBSP·폭 없는 공백 등만) null. 기준은 TextPattern.HAS_VISIBLE이다 */
    private static String blankToNull(String value) {
        return value == null || !value.matches(TextPattern.HAS_VISIBLE) ? null : value.strip();
    }

    public boolean isPublic() {
        return status == ItemQuestionStatus.PUBLIC;
    }

    public boolean isSolved() {
        return solvedAt != null;
    }

    /** 질문자가 해결됐다고 표시한다. 이미 해결이면 처음 표시한 시각을 그대로 둔다 */
    public void markSolved(LocalDateTime now) {
        if (solvedAt == null) {
            solvedAt = Objects.requireNonNull(now, "now");
        }
    }

    /** 해결 표시를 푼다 */
    public void unmarkSolved() {
        solvedAt = null;
    }

    /** 관리자 숨김·숨김 해제 */
    public void changeStatus(ItemQuestionStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }
}
