package com.trendizm.backend.feed.application.port.out;

import com.trendizm.backend.feed.domain.entity.FeedClick;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * 구현체는 adapter/out/persistence/JpaFeedClickRepository (Spring Data가 자동 구현).
 * 같은 회원의 클릭 반영이 동시에 돌 수 있어서(1분마다 확인, 피드 페이지 진입), 새 줄은 insertIfAbsent로 넣고
 * 있는 줄은 잠가서(findByUserIdAndFeedIdInForUpdate) 엔티티 메서드로 더한다.
 */
public interface FeedClickRepository {

    FeedClick save(FeedClick feedClick);

    /**
     * 회원·피드 줄이 없으면 넣는다. 이미 있으면 아무것도 하지 않는다(동시에 불러도 한 줄만 생긴다).
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(UUID id, Long userId, Long feedId, LocalDateTime lastClickedAt, int clickCount);

    /**
     * 회원이 누른 피드 중 feedIds(비어 있으면 안 된다)의 줄을 피드 id 순으로 잠가서 가져온다. 잠그는 순서를 일정하게 해서
     * 같은 회원의 반영 두 개가 서로 기다리지 않게 한다. 구현은 JpaFeedClickRepository의 @Query
     */
    List<FeedClick> findByUserIdAndFeedIdInForUpdate(Long userId, Collection<Long> feedIds);

    /** 회원이 최근에 누른 피드부터 pageable 크기만큼 */
    List<FeedClick> findByUserIdOrderByLastClickedAtDesc(Long userId, Pageable pageable);

    /** 회원의 클릭 기록을 모두 지우고 지운 수를 준다(탈퇴 회원 익명화). 구현은 JpaFeedClickRepository의 @Query */
    int deleteAllOfUser(Long userId);

    /** 마지막으로 누른 시각이 before보다 이른 줄을 지우고 지운 수를 준다(보관 기간). INDEX(last_clicked_at)로 찾는다 */
    int deleteLastClickedBefore(LocalDateTime before);
}
