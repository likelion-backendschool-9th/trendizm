package com.trendizm.backend.activity.application.port.out;

import com.trendizm.backend.activity.domain.entity.UserActivityLog;
import com.trendizm.backend.activity.domain.enums.ActivityAction;
import com.trendizm.backend.activity.domain.enums.ActivityTargetType;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaUserActivityLogRepository */
public interface UserActivityLogRepository {

    UserActivityLog save(UserActivityLog log);

    /** 회원의 활동을 최신순으로. INDEX(user_id, created_at)로 찾는다 */
    List<UserActivityLog> findByUserIdAndActionAndTargetTypeOrderByCreatedAtDescIdDesc(
            Long userId, ActivityAction action, ActivityTargetType targetType, Pageable pageable);

    /** 회원의 기록을 모두 지우고 지운 수를 준다(탈퇴 회원 익명화) */
    int deleteAllOfUser(Long userId);

    /** before보다 먼저 남긴 기록을 지우고 지운 수를 준다(보관 기간). INDEX(created_at)로 찾는다 */
    int deleteCreatedBefore(LocalDateTime before);
}
