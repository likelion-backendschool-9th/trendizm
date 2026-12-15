package com.trendizm.backend.item.application.port.out;

import com.trendizm.backend.item.application.port.out.external.CountByKey;
import java.util.Collection;
import java.util.List;

/** 추천 아이템 "추천해요"(item_likes) 저장소. 구현체는 adapter/out/persistence/JpaItemLikeRepository */
public interface ItemLikeRepository {

    /**
     * 추천을 추가한다. 이미 있으면 아무것도 하지 않는다(동시에 눌러도 한 줄만 생긴다).
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(Long itemId, Long userId);

    /** @return 지운 행 수 */
    int deleteByItemIdAndUserId(Long itemId, Long userId);

    /** 아이템 id별 추천 수. 추천이 없는 아이템은 결과에 없다 */
    List<CountByKey> countGroupByItemId(Collection<Long> itemIds);

    /** 이 회원이 추천한 아이템 id (주어진 아이템 중에서) */
    List<Long> findLikedItemIds(Long userId, Collection<Long> itemIds);
}
