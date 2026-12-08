package com.trendizm.backend.item.application.port.out;

import com.trendizm.backend.item.domain.entity.ItemUserBlock;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaItemUserBlockRepository (Spring Data가 자동 구현) */
public interface ItemUserBlockRepository {

    /**
     * 차단을 추가한다. 이미 있으면 아무것도 하지 않는다(동시에 눌러도 한 줄만 생긴다).
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(Long blockerId, Long blockedId);

    /** blockerId가 blockedId를 차단했는지. 알림을 보내기 전에 받는 사람이 상대를 차단했는지 볼 때 쓴다 */
    boolean existsByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    /** 이 회원이 차단한 회원 id */
    List<Long> findBlockedIds(Long blockerId);

    /** 내 차단 목록 (최근에 차단한 것부터) */
    List<ItemUserBlock> findByBlockerIdOrderByIdDesc(Long blockerId);

    /** 내 차단 하나를 푼다. 남의 차단 id면 지우지 않는다. @return 지운 행 수 */
    int deleteByIdAndBlockerId(Long id, Long blockerId);

    /** 이 회원이 한 차단을 모두 지운다. 탈퇴 익명화 때 쓴다 */
    int deleteByBlockerId(Long blockerId);
}
