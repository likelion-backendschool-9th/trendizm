package com.trendizm.backend.accuse.application.port.out;

import com.trendizm.backend.accuse.domain.entity.AccuseSetting;
import java.util.Optional;

/** 신고 설정 저장소(out 포트). 구현체는 adapter/out/persistence/JpaAccuseSettingRepository */
public interface AccuseSettingRepository {

    Optional<AccuseSetting> findById(Long id);

    AccuseSetting save(AccuseSetting setting);
}
