package com.trendizm.backend.admin.domain.enums;

/**
 * 관리자 호불호 평점 관리의 특성 TOP5 항목. code는 회원 사용자화 정보 항목 이름(user_profile_attributes.attribute,
 * further_questions.code)과 같다. admin은 member의 상수를 참조할 수 없어 값을 적어 두고,
 * 질문 SQL(db/further-questions.sql)에 있는지는 RatingTraitAttributeTest가 검사한다.
 * 순서는 화면에 보여 주는 순서다. README의 특성 목록에서 저장하지 않는 BMI를 뺐다(#168)
 */
public enum RatingTraitAttribute {

    AGE_GROUP("ageGroup", "연령대"),
    GENDER("gender", "성별"),
    MBTI("mbti", "MBTI"),
    OCCUPATION("occupation", "직업"),
    HOBBIES("hobbies", "취미");

    private final String code;
    private final String label;

    RatingTraitAttribute(String code, String label) {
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
