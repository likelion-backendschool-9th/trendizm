package com.trendizm.backend.save.application.port.out;

import com.trendizm.backend.save.domain.entity.Save;
import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 저장(saves) 저장소. 구현체는 adapter/out/persistence/JpaSaveRepository */
public interface SaveRepository {

    Save save(Save save);

    /**
     * 저장을 추가한다. 이미 있으면 아무것도 하지 않는다(동시에 눌러도 한 줄만 생긴다).
     * targetContent는 SaveTargetContent의 이름(name())이다.
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(Long userId, String targetContent, Long targetId);

    boolean existsByUserIdAndTargetContentAndTargetId(Long userId, SaveTargetContent targetContent, Long targetId);

    /** @return 지운 행 수 */
    int deleteByUserIdAndTargetContentAndTargetId(Long userId, SaveTargetContent targetContent, Long targetId);

    Page<Save> findByUserId(Long userId, Pageable pageable);

    /** 회원이 저장한 수(숨겨진 대상 포함). (user_id, created_at) 인덱스로 센다 */
    long countByUserId(Long userId);

    Page<Save> findByUserIdAndTargetContent(Long userId, SaveTargetContent targetContent, Pageable pageable);

    /** @return 지운 행 수 */
    int deleteByUserId(Long userId);
}
