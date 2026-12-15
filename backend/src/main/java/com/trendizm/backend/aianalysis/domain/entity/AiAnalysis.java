package com.trendizm.backend.aianalysis.domain.entity;

import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisReason;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisStatus;
import com.trendizm.backend.global.entity.BaseTimeEntity;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * ai_analyses 테이블. 문서 하나의 AI 검토 결과(#60 4번). 대상 하나에 한 행이고, 글이 바뀌어 다시 검토하면 고친다.
 * 대상은 신고(accuses)처럼 target(대상 테이블 이름) + target_id로 가리킨다(FK 없음). 지금은 밈 문서(memes)만 검토한다.
 * AI는 표시(flagged)만 하고, 경고·숨김은 관리자가 정한다. 관리자가 확인하면 checked_at을 채운다.
 * - checked_by: "AI 표시 지우기"를 누른 관리자. 숨김·경고로 확인됐으면 NULL이다(숨김·경고 API는 관리자를 따로 남기지 않는다)
 */
@Entity
@Table(name = "ai_analyses",
        uniqueConstraints = @UniqueConstraint(name = "uk_ai_analyses_target", columnNames = {"target", "target_id"}),
        indexes = @Index(name = "idx_ai_analyses_flagged", columnList = "flagged, checked_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiAnalysis extends BaseTimeEntity {

    /** 밈 문서. lookup의 Meme.TABLE_NAME과 같은 값이다(aianalysis는 lookup 엔티티를 참조할 수 없어 적어 두고, 테스트가 같은지 확인한다) */
    public static final String MEMES = "memes";

    /** explanation 칼럼 길이. AI가 더 길게 주면 자른다 */
    public static final int MAX_EXPLANATION_LENGTH = 300;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String target;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AiAnalysisStatus status;

    /** AI가 부적절하다고 표시했는지 */
    @Column(nullable = false)
    private boolean flagged;

    /** 표시한 이유. flagged일 때만 */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private AiAnalysisReason reason;

    /** AI가 준 설명(관리자용). flagged일 때만 */
    @Column(length = MAX_EXPLANATION_LENGTH)
    private String explanation;

    /** Gemini safetyRatings 원문(JSON) */
    @Column(columnDefinition = "text")
    private String safety;

    /** 검토할 글의 SHA-256 (16진수 64자). 같으면 다시 부르지 않는다 */
    @Column(name = "content_hash", length = 64)
    private String contentHash;

    /** 검토한 모델 이름 */
    @Column(length = 50)
    private String model;

    /** 마지막으로 검토를 마친 시각 */
    private LocalDateTime analyzedAt;

    /** 관리자가 확인한 시각. 글이 바뀌어 다시 표시되면 NULL로 돌린다 */
    private LocalDateTime checkedAt;

    /** "AI 표시 지우기"를 누른 관리자 id (users.id) */
    private Long checkedBy;

    private AiAnalysis(String target, Long targetId, String contentHash) {
        this.target = Objects.requireNonNull(target, "target");
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.contentHash = contentHash;
        this.status = AiAnalysisStatus.PENDING;
    }

    /** 검토할 글이 생겼다(아직 결과 없음) */
    public static AiAnalysis create(String target, Long targetId, String contentHash) {
        return new AiAnalysis(target, targetId, contentHash);
    }

    /** 지금 글·모델로 검토를 마쳤는지. 그러면 다시 부르지 않는다 */
    public boolean isAnalyzed(String hash, String model) {
        return status == AiAnalysisStatus.DONE && Objects.equals(contentHash, hash) && Objects.equals(this.model, model);
    }

    /** 검토할 글이 바뀌었다. 결과가 나올 때까지 이전 결과(표시 여부)는 그대로 둔다 */
    public void requestAgain(String hash) {
        this.contentHash = hash;
        this.status = AiAnalysisStatus.PENDING;
    }

    /**
     * 검토를 마쳤다. 표시됐으면 관리자 확인을 비운다(새 글이 다시 표시된 것이라 다시 봐야 한다).
     * 표시되지 않았으면 이유·설명을 지운다
     */
    public void complete(boolean flagged, AiAnalysisReason reason, String explanation, String safety, String model,
                         LocalDateTime now) {
        this.status = AiAnalysisStatus.DONE;
        this.flagged = flagged;
        this.reason = flagged ? (reason == null ? AiAnalysisReason.ETC : reason) : null;
        this.explanation = flagged ? truncate(explanation) : null;
        this.safety = safety;
        this.model = model;
        this.analyzedAt = now;
        if (flagged) {
            this.checkedAt = null;
            this.checkedBy = null;
        }
    }

    /** 검토에 실패했다. 이전 결과는 그대로 둔다 */
    public void fail() {
        this.status = AiAnalysisStatus.FAILED;
    }

    /** 표시됐고 아직 관리자가 확인하지 않았는지(관리자 "AI 확인 필요"에 보인다) */
    public boolean needsCheck() {
        return flagged && checkedAt == null;
    }

    /** 관리자가 확인했다. adminId는 "AI 표시 지우기"면 그 관리자, 숨김·경고로 확인됐으면 null */
    public void check(Long adminId, LocalDateTime now) {
        this.checkedAt = now;
        this.checkedBy = adminId;
    }

    private static String truncate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        return stripped.length() <= MAX_EXPLANATION_LENGTH ? stripped : stripped.substring(0, MAX_EXPLANATION_LENGTH);
    }
}
