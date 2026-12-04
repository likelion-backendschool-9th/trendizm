package com.trendizm.backend.point.application.port.out;

import com.trendizm.backend.point.domain.entity.PointCharge;
import java.util.Optional;

/** 구현체는 adapter/out/persistence/JpaPointChargeRepository (Spring Data가 자동 구현). */
public interface PointChargeRepository {

    PointCharge save(PointCharge charge);

    /** 잠그지 않고 읽는다 */
    Optional<PointCharge> findByOrderId(String orderId);

    /** 행을 잠그고 읽는다 (SELECT ... FOR UPDATE). 상태를 바꾸고 포인트를 지급할 때 쓴다 */
    Optional<PointCharge> findByOrderIdForUpdate(String orderId);
}
