package com.trendizm.backend.item.application.port.out.external;

import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.util.List;

/** 아이템 하나의 광고 표시 (ItemRepository.findAdDisclosures 결과). 설명 같은 큰 칼럼은 읽지 않는다 */
public interface ItemAdDisclosureRow {

    Long getId();

    /** 이 칸이 생기기 전에 등록한 아이템은 null */
    List<ItemAdDisclosure> getAdDisclosures();
}
