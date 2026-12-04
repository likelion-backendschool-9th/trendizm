package com.trendizm.backend.member.domain;

/**
 * 사용자화 정보 질문 code 중 다른 도메인에 넘기는 것 (MemberService.findProfiles, #142).
 * 질문과 선택지는 DB(further_questions, further_question_options)에 있다. 처음 넣는 내용은
 * src/main/resources/db/further-questions.sql이고, 운영에는 배포 뒤 한 번 직접 실행한다(docs/deploy.md '사용자화 정보 질문').
 * 회원 정보 항목(user_profile_attributes) 이름도 질문 code와 같다.
 */
public final class FurtherQuestionCatalog {

    public static final String AGE_GROUP = "ageGroup";
    public static final String GENDER = "gender";
    public static final String MBTI = "mbti";

    private FurtherQuestionCatalog() {
    }
}
