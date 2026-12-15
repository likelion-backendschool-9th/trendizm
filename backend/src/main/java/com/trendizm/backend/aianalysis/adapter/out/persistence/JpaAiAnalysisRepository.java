package com.trendizm.backend.aianalysis.adapter.out.persistence;

import com.trendizm.backend.aianalysis.application.port.out.AiAnalysisRepository;
import com.trendizm.backend.aianalysis.domain.entity.AiAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaAiAnalysisRepository extends JpaRepository<AiAnalysis, Long>, AiAnalysisRepository {
}
