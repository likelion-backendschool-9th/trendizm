package com.trendizm.backend.member.application.port;

import com.trendizm.backend.member.application.dto.MemberFurtherInfo;
import java.util.Collection;

/**
 * 가입 직후 추가정보 입력(사용자화 정보, 노션 WBS 3.5, #142).
 * - 질문 화면: further_questions·further_question_options (둘끼리만 연결)
 * - 회원 정보: user_profile_attributes·user_profile_values ("항목 = 값". 항목 이름은 질문 code와 같다)
 * 화면은 선택지 id로 주고받고, 저장할 때 선택지 이름 글자로 바꿔 회원 정보에 넣는다. 질문을 고쳐도 저장된 값은 그대로다.
 * 다른 도메인이 회원의 연령대·성별·MBTI를 가져갈 때는 MemberService.findProfiles를 쓴다.
 */
public interface MemberFurtherService {

    /**
     * 질문 전체와 내가 고른 선택지. 저장된 값과 이름이 같은 선택지를 고른 것으로 본다(질문을 고쳐 이름이 없어진 값은 빠진다).
     * "응답하지 않음"류는 저장하지 않으므로 고른 것으로 돌아오지 않는다.
     * 회원이 없거나 탈퇴했으면 UNAUTHORIZED
     */
    MemberFurtherInfo getFurther(Long memberId);

    /**
     * 내 답을 optionIds로 바꾼다. 화면에 보이는 선택지와 이름이 같은 값 중 빠진 것만 지우고 새로 고른 것만 넣는다.
     * "응답하지 않음"류는 값으로 저장하지 않는다. 빈 목록이면 화면에 보이는 선택지의 값을 모두 지운다.
     * 없는 선택지가 있거나, 하나만 고르는 질문에 둘 이상 고르면 MEMBER_INVALID_FURTHER_ANSWER(400).
     * 최소 개수는 검사하지 않는다(화면에서 질문마다 건너뛸 수 있다). 회원이 없거나 탈퇴했으면 UNAUTHORIZED
     */
    MemberFurtherInfo saveFurther(Long memberId, Collection<Long> optionIds);

    /**
     * 질문이 하나도 없으면 FurtherQuestionCatalog로 채우고, 질문 code마다 회원 정보 항목(user_profile_attributes)이 없으면 만든다.
     * 서버를 켤 때 FurtherQuestionInitializer가 부른다
     */
    void initQuestionsIfEmpty();
}
