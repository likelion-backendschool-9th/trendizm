package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.FurtherQuestionRepository;
import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

/** FurtherQuestionRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaFurtherQuestionRepository extends JpaRepository<FurtherQuestion, Long>, FurtherQuestionRepository {
}
