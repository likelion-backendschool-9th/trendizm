package com.trendizm.backend.member.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * further_question_options 테이블. 사용자화 정보 질문의 선택지 (#142).
 * label은 화면에 그대로 보여 주고, 다른 도메인에도 그대로 넘긴다(예: 추천 아이템의 등록자 연령대 "20대 초반").
 */
@Entity
@Table(name = "further_question_options",
        indexes = @Index(name = "idx_further_question_options_question", columnList = "question_id, sort_order"),
        uniqueConstraints = @UniqueConstraint(name = "uk_further_question_options_label",
                columnNames = {"question_id", "label"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FurtherQuestionOption {

    /** label 칼럼 길이. 아이템의 등록자 연령대·성별 칼럼(10자)에 복사되는 값도 있다 */
    public static final int MAX_LABEL_LENGTH = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 이 선택지가 속한 질문 (further_questions.id) */
    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(nullable = false, length = MAX_LABEL_LENGTH)
    private String label;

    /**
     * "선택 안 함"·"응답하지 않음"처럼 답하지 않겠다는 선택지면 true.
     * 다른 도메인에 회원 정보를 넘길 때(MemberService.findProfiles) 이 답은 입력하지 않은 것(null)으로 본다
     */
    @Column(name = "no_answer", nullable = false)
    private boolean noAnswer;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public static FurtherQuestionOption create(Long questionId, String label, boolean noAnswer, int sortOrder) {
        FurtherQuestionOption option = new FurtherQuestionOption();
        option.questionId = Objects.requireNonNull(questionId, "questionId");
        option.label = Objects.requireNonNull(label, "label");
        option.noAnswer = noAnswer;
        option.sortOrder = sortOrder;
        return option;
    }
}
