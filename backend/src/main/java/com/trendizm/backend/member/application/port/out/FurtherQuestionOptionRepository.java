package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.FurtherQuestionOption;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaFurtherQuestionOptionRepository */
public interface FurtherQuestionOptionRepository {

    FurtherQuestionOption save(FurtherQuestionOption option);

    /** 질문 순서와 상관없이 질문 id, 선택지 순서대로 */
    List<FurtherQuestionOption> findAllByOrderByQuestionIdAscSortOrderAsc();

    /** 없는 id는 빠진다 */
    List<FurtherQuestionOption> findAllById(Iterable<Long> ids);
}
