package com.trendizm.backend.rating.domain.enums;

/**
 * 평점 상세의 "주로 이런 사람들이 좋아했어요/싫어했어요"(공통 특성 TOP5) 항목.
 * code는 회원 사용자화 정보 항목 이름(user_profile_attributes.attribute, further_questions.code)과 같다.
 * rating은 member의 상수를 참조할 수 없어 값을 적어 두고, 질문 SQL(db/further-questions.sql)에 있는지는 AudienceTraitTest가 검사한다.
 * 항목과 순서는 관리자 평점 관리의 특성(admin RatingTraitAttribute)과 같게 둔다. 순서는 화면에 보여 주는 순서다
 */
public enum AudienceTrait {

    AGE_GROUP("ageGroup", "연령대"),
    GENDER("gender", "성별"),
    MBTI("mbti", "MBTI"),
    OCCUPATION("occupation", "직업"),
    HOBBIES("hobbies", "취미");

    private final String code;
    private final String label;

    AudienceTrait(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }
}
