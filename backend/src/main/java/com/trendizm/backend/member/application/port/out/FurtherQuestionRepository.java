package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaFurtherQuestionRepository */
public interface FurtherQuestionRepository {

    FurtherQuestion save(FurtherQuestion question);

    long count();

    /** 화면 순서대로 */
    List<FurtherQuestion> findAllByOrderBySortOrderAsc();
}
