package com.trendizm.backend.point.application.port.out;

import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.enums.PointType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaPointHistoryRepository (Spring Data가 자동 구현). */
public interface PointHistoryRepository {

    PointHistory save(PointHistory history);

    Page<PointHistory> findByUserIdAndTypeIn(Long userId, Collection<PointType> types, Pageable pageable);

    boolean existsByItemUnlockIdAndType(Long itemUnlockId, PointType type);

    boolean existsByRatingIdAndType(Long ratingId, PointType type);

    /** 회원의 내역 전체를 처음부터 (기존 잔액을 묶음으로 옮길 때 다시 계산한다) */
    List<PointHistory> findByUserIdOrderByIdAsc(Long userId);
}
