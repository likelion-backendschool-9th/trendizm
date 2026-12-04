package com.trendizm.backend.member.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * further_questions 테이블. 가입 직후 추가정보 입력(/signup/further)에서 묻는 사용자화 정보 질문 (3.5, #142).
 * 질문과 선택지는 db/further-questions.sql로 DB에 직접 넣는다(운영은 배포 뒤 한 번, 관리자 수정 화면은 아직 없다).
 */
@Entity
@Table(name = "further_questions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FurtherQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 다른 도메인과 화면이 질문을 가리킬 때 쓰는 이름. 예: "ageGroup" */
    @Column(nullable = false, unique = true, length = 30)
    private String code;

    /** 질문 문장. 예: "연령대를 알려주세요." */
    @Column(nullable = false, length = 100)
    private String title;

    /** 질문 아래 조건 안내. 예: "하나만 선택해주세요." */
    @Column(nullable = false, length = 100)
    private String hint;

    /** true면 여러 개, false면 하나만 고른다 */
    @Column(nullable = false)
    private boolean multiple;

    /** 화면에서 "다음"을 누르려면 골라야 하는 최소 개수. 건너뛰기는 언제든 할 수 있어 서버는 검사하지 않는다 */
    @Column(name = "min_select", nullable = false)
    private int minSelect;

    /** 화면에 보여 주는 순서 */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public static FurtherQuestion create(String code, String title, String hint, boolean multiple, int minSelect,
                                         int sortOrder) {
        FurtherQuestion question = new FurtherQuestion();
        question.code = Objects.requireNonNull(code, "code");
        question.title = Objects.requireNonNull(title, "title");
        question.hint = Objects.requireNonNull(hint, "hint");
        question.multiple = multiple;
        question.minSelect = minSelect;
        question.sortOrder = sortOrder;
        return question;
    }
}
