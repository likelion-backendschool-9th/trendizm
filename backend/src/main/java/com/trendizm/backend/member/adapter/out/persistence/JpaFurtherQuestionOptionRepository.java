package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.FurtherQuestionOptionRepository;
import com.trendizm.backend.member.domain.entity.FurtherQuestionOption;
import org.springframework.data.jpa.repository.JpaRepository;

/** FurtherQuestionOptionRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaFurtherQuestionOptionRepository
        extends JpaRepository<FurtherQuestionOption, Long>, FurtherQuestionOptionRepository {
}
