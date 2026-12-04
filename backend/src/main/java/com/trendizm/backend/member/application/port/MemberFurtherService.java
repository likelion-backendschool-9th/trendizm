package com.trendizm.backend.member.application.port;

import com.trendizm.backend.member.application.dto.MemberFurtherInfo;
import java.util.Collection;

/**
 * 가입 직후 추가정보 입력(사용자화 정보, 노션 WBS 3.5, #142). 질문과 선택지는 테이블로 관리한다.
 * 다른 도메인이 회원의 연령대·성별·MBTI를 가져갈 때는 MemberService.findProfiles를 쓴다.
 */
public interface MemberFurtherService {

    /** 질문 전체와 내가 고른 선택지. 회원이 없거나 탈퇴했으면 UNAUTHORIZED */
    MemberFurtherInfo getFurther(Long memberId);

    /**
     * 내 답을 optionIds로 바꾼다(전에 고른 답은 모두 지운다). 빈 목록이면 답을 모두 지운다.
     * 없는 선택지가 있거나, 하나만 고르는 질문에 둘 이상 고르면 MEMBER_INVALID_FURTHER_ANSWER(400).
     * 최소 개수는 검사하지 않는다(화면에서 질문마다 건너뛸 수 있다). 회원이 없거나 탈퇴했으면 UNAUTHORIZED
     */
    MemberFurtherInfo saveFurther(Long memberId, Collection<Long> optionIds);

    /** 질문이 하나도 없으면 FurtherQuestionCatalog로 채운다. 서버를 켤 때 FurtherQuestionInitializer가 부른다 */
    void initQuestionsIfEmpty();
}
