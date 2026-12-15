package com.trendizm.backend.item.application.port.out;

import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.external.ItemAdDisclosureRow;
import com.trendizm.backend.item.application.port.out.external.ItemPreviewRow;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.enums.ItemStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 추천 아이템(items) 저장소. 구현체는 adapter/out/persistence/JpaItemRepository (Spring Data가 자동 구현) */
public interface ItemRepository {

    Item save(Item item);

    Optional<Item> findById(Long id);

    /** 추천 아이템을 잠가서 읽는다. 관리자 숨김이 겹쳐도 차례로 처리돼 상태 변화를 한 번만 판단한다 */
    Optional<Item> findByIdForUpdate(Long id);

    List<Item> findByQuestionIdAndStatusOrderByIdAsc(Long questionId, ItemStatus status);

    /** 관리자 신고 목록에 붙일 추천 아이템 */
    List<Item> findByIdIn(Collection<Long> ids);

    /** 회원이 등록한 추천 아이템 전부(숨긴 것 포함). 탈퇴 회원 익명화 때 복사해 둔 연령대·성별을 비운다 */
    List<Item> findByUserId(Long userId);

    /**
     * 여러 질문 글의 공개 추천 아이템 미리보기. 질문마다 "추천해요" 많은 순(같으면 먼저 등록한 순) 상위 limit개만,
     * 미리보기에 쓰는 칼럼만 DB에서 골라 온다. 결과는 질문 id, 순위 순서다
     */
    List<ItemPreviewRow> findTopPreviews(Collection<Long> questionIds, int limit);

    /** 미리보기에 붙일 광고 표시. jsonb라 네이티브 쿼리(findTopPreviews)에 넣지 않고 따로 조회한다 */
    List<ItemAdDisclosureRow> findAdDisclosures(Collection<Long> itemIds);

    long countByQuestionIdAndStatus(Long questionId, ItemStatus status);

    /** 질문 id별 공개 추천 아이템 수. 공개 추천이 없는 질문은 결과에 없다 */
    List<CountByKey> countGroupByQuestionId(Collection<Long> questionIds);

    /** 작성자 id별 추천 아이템 수(숨긴 아이템 포함). 하나도 없는 회원은 결과에 없다 */
    List<CountByKey> countGroupByUserId(Collection<Long> userIds);

    /** 회원이 등록한 추천 아이템(숨긴 것 포함)을 페이지로. 정렬은 pageable로 준다 */
    Page<Item> findByUserId(Long userId, Pageable pageable);
}
