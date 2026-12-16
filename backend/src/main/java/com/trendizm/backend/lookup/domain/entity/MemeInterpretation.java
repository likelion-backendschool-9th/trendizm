package com.trendizm.backend.lookup.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;

/**
 * meme_interpretations 테이블. 회원이 직접 쓰는 밈 의견(뜻 한 줄 + 본문)이다.
 * 사용 예문은 examples에 줄바꿈으로 이어 저장하고, 없으면 null이다.
 * 찬성·반대 수는 목록을 신뢰도순(찬성 - 반대)으로 정렬하려고 여기에 모아 둔다. 투표 기능에서 늘리고 줄인다.
 * 작성자는 다른 도메인(member) 엔티티를 참조하지 않고 id만 저장한다.
 * DynamicUpdate: 수정할 때 바뀐 칼럼만 UPDATE한다. 수정하는 사이 들어온 투표 수를 읽어 둔 옛 값으로 덮어쓰지 않게 한다.
 * 관리자가 숨기면(status = HIDDEN) 목록·단건 조회·투표·댓글에서 없는 의견으로 본다. 행과 투표는 그대로 남는다.
 */
@Entity
@DynamicUpdate
@Table(name = MemeInterpretation.TABLE_NAME, indexes = {
        // 문서의 공개 의견을 찾거나 셀 때 테이블 행을 읽지 않고 인덱스만으로 끝낸다. memeId만으로 찾을 때도 쓴다
        @Index(name = "idx_meme_interpretations_meme_id_status", columnList = "memeId, status"),
        // 회원별 의견 수(관리자 회원 관리)
        @Index(name = "idx_meme_interpretations_user_id", columnList = "userId")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemeInterpretation extends BaseTimeEntity {

    /** 테이블 이름. 신고(accuses.target)에도 이 값을 대상 종류로 넘긴다 */
    public static final String TABLE_NAME = "meme_interpretations";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 의견이 달린 문서 id (memes.id) */
    @Column(nullable = false)
    private Long memeId;

    /** 작성한 회원 id (users.id) */
    @Column(nullable = false)
    private Long userId;

    /** 뜻 한 줄 요약 */
    @Column(nullable = false, length = 100)
    private String meaning;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    /** 사용 예문. 줄바꿈으로 이어 한 칸에 저장하고, 없으면 null */
    @Column(columnDefinition = "text")
    private String examples;

    @Column(nullable = false)
    private int agreeCount;

    @Column(nullable = false)
    private int disagreeCount;

    /**
     * 공개 상태. 기본값(DEFAULT 'PUBLIC')은 이미 의견이 있는 DB에 칼럼을 추가할 때 기존 행을 채우려고 둔다.
     * 운영 DB에는 같은 정의와 CHECK(PUBLIC, HIDDEN)를 먼저 반영해 두었다
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @ColumnDefault("'PUBLIC'")
    private MemeInterpretationStatus status;

    /** 작성자가 지운 시각. 지우지 않았으면 null(논리 삭제). 지운 의견은 숨김 상태이기도 해서 공개 조회에서 저절로 빠진다 */
    private LocalDateTime deletedAt;

    private MemeInterpretation(Long memeId, Long userId, String meaning, String content, List<String> examples) {
        this.memeId = memeId;
        this.userId = userId;
        this.meaning = meaning;
        this.content = content;
        this.examples = joinExamples(examples);
        this.status = MemeInterpretationStatus.PUBLIC;
    }

    /** 찬성·반대 수는 0에서 시작한다. 예문이 없으면 null */
    public static MemeInterpretation create(Long memeId, Long userId, String meaning, String content) {
        return create(memeId, userId, meaning, content, List.of());
    }

    /** 찬성·반대 수는 0에서 시작한다. examples가 비어 있으면 null로 저장한다 */
    public static MemeInterpretation create(
            Long memeId, Long userId, String meaning, String content, List<String> examples) {
        return new MemeInterpretation(memeId, userId, meaning, content, examples);
    }

    public void edit(String meaning, String content, List<String> examples) {
        this.meaning = Objects.requireNonNull(meaning, "meaning");
        this.content = Objects.requireNonNull(content, "content");
        this.examples = joinExamples(examples);
    }

    /** 저장된 예문. 없으면 빈 목록. 예문 안 줄바꿈은 저장 전에 막으므로 줄마다 예문 하나다 */
    public List<String> exampleLines() {
        if (examples == null || examples.isEmpty()) {
            return List.of();
        }
        return List.of(examples.split("\n", -1));
    }

    /** 예문을 줄바꿈으로 잇는다. 없거나 비어 있으면 null */
    private static String joinExamples(List<String> examples) {
        if (examples == null || examples.isEmpty()) {
            return null;
        }
        return String.join("\n", examples);
    }

    /** 작성자가 지운다(행은 남긴다) */
    public void markDeleted(LocalDateTime now) {
        this.deletedAt = Objects.requireNonNull(now, "now");
        this.status = MemeInterpretationStatus.HIDDEN;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isWrittenBy(Long userId) {
        return this.userId.equals(userId);
    }

    /** 관리자 숨김 */
    public void hide() {
        this.status = MemeInterpretationStatus.HIDDEN;
    }

    public boolean isHidden() {
        return status == MemeInterpretationStatus.HIDDEN;
    }

    /**
     * 뜻·설명·예문을 빈 줄로 이은 글. 관리자 신고 내역의 지금 글과 신고 당시 글이 같은 모양이 되게 여기서 만든다.
     * 예문이 있으면 끝에 "예문:"과 글머리표 줄을 붙인다. 예문이 없으면 예문 기능 전과 같은 글이다(기존 신고에 바뀐 글이 잘못 뜨지 않게)
     */
    public String getText() {
        String text = content.isBlank() ? meaning : meaning + "\n\n" + content;
        List<String> lines = exampleLines();
        return lines.isEmpty() ? text : text + "\n\n예문:\n- " + String.join("\n- ", lines);
    }
}
