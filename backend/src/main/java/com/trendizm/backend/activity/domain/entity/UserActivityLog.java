package com.trendizm.backend.activity.domain.entity;

import com.trendizm.backend.activity.domain.enums.ActivityAction;
import com.trendizm.backend.activity.domain.enums.ActivityTargetType;
import com.trendizm.backend.global.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * user_activity_logs 테이블. 로그인 회원의 개인 활동 기록(최근 본 밈 등, #194). 한 번의 활동 = 행 하나이고 고치지 않는다.
 * 같은 기록(회원·행동·대상·검색어)은 10분 안에 한 번만 남긴다(ActivityServiceImpl). 90일 지나면 지우고, 탈퇴 회원 익명화 때 바로 지운다.
 * 인기 검색어는 이 테이블이 아니라 Redis 집계다(비로그인 포함, 개인 기록 없음).
 */
@Entity
@Table(name = "user_activity_logs", indexes = {
        @Index(name = "idx_user_activity_logs_user", columnList = "user_id, created_at"),
        @Index(name = "idx_user_activity_logs_created", columnList = "created_at")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserActivityLog extends BaseCreatedEntity {

    /** keyword 칼럼 길이. 밈 검색어 길이 제한(100자)과 같다 */
    public static final int MAX_KEYWORD_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ActivityAction action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ActivityTargetType targetType;

    /** 본 대상의 id(FK 없음). 검색이면 null */
    private Long targetId;

    /** 검색어(정규화한 값). SEARCH일 때만 */
    @Column(length = MAX_KEYWORD_LENGTH)
    private String keyword;

    private UserActivityLog(Long userId, ActivityAction action, ActivityTargetType targetType, Long targetId,
                            String keyword) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.action = Objects.requireNonNull(action, "action");
        this.targetType = Objects.requireNonNull(targetType, "targetType");
        this.targetId = targetId;
        this.keyword = keyword;
    }

    /** 보통은 view·search를 쓴다. SEARCH면 keyword가, 그 밖이면 targetId가 있어야 한다 */
    public static UserActivityLog create(Long userId, ActivityAction action, ActivityTargetType targetType, Long targetId,
                                         String keyword) {
        if (action == ActivityAction.SEARCH) {
            return new UserActivityLog(userId, action, targetType, null, Objects.requireNonNull(keyword, "keyword"));
        }
        return new UserActivityLog(userId, action, targetType, Objects.requireNonNull(targetId, "targetId"), null);
    }

    /** 대상을 봤다. 예: 밈 문서 보기 = view(회원, MEME, 문서 id) */
    public static UserActivityLog view(Long userId, ActivityTargetType targetType, Long targetId) {
        return create(userId, ActivityAction.VIEW, targetType, targetId, null);
    }

    /** 검색했다. 검색어는 정규화한 값이고 100자를 넘지 않는다(서비스가 넘는 것은 남기지 않는다) */
    public static UserActivityLog search(Long userId, ActivityTargetType targetType, String keyword) {
        return create(userId, ActivityAction.SEARCH, targetType, null, keyword);
    }
}
