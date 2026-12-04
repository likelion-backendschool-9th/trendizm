package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.MemberFurtherAnswer;
import java.util.Collection;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaMemberFurtherAnswerRepository */
public interface MemberFurtherAnswerRepository {

    <S extends MemberFurtherAnswer> List<S> saveAll(Iterable<S> answers);

    List<MemberFurtherAnswer> findByUserId(Long userId);

    /** 그 회원의 답을 모두 지운다(탈퇴 회원 익명화). 지운 행 수 */
    int deleteByUserId(Long userId);

    /** 그 회원의 답 중 고른 선택지(optionIds)만 지운다. 다시 저장할 때 빠진 답을 지우는 데 쓴다. 지운 행 수 */
    int deleteByUserIdAndOptionIdIn(Long userId, Collection<Long> optionIds);

    /**
     * 회원들이 질문 codes에 고른 답의 선택지 이름. 답하지 않겠다는 선택지(no_answer)는 빠진다.
     * 다른 도메인에 회원 정보를 넘길 때(MemberService.findProfiles) 쓴다
     */
    List<FurtherAnswerRow> findAnswerLabels(Collection<Long> userIds, Collection<String> codes);
}
