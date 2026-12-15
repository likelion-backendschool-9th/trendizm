package com.trendizm.backend.accuse.adapter.out.persistence;

import com.trendizm.backend.accuse.application.port.out.AccuseSettingRepository;
import com.trendizm.backend.accuse.domain.entity.AccuseSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaAccuseSettingRepository extends JpaRepository<AccuseSetting, Long>, AccuseSettingRepository {
}
