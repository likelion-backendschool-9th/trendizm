package com.trendizm.backend.accuse.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * accuse_settings 테이블. 신고 설정 한 줄(id는 늘 1). 지금은 신고 누적 자동 숨김(#210) 설정만 둔다.
 * 관리자가 화면에서 켜고 끄며, 서버를 다시 켜도 유지된다. 행이 없으면 기본값(꺼짐, 기준 10)으로 본다.
 * id를 직접 정하는 한 줄 테이블이라 생성·수정 시각 자동 기록(BaseTimeEntity) 대신 바꿀 때 updated_at을 직접 채운다
 */
@Entity
@Table(name = "accuse_settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccuseSetting {

    /** 설정은 한 줄뿐이라 id가 늘 이 값이다 */
    public static final long SINGLE_ID = 1L;
    /** 자동 숨김 기준 수 기본값과 허용 범위 */
    public static final int DEFAULT_AUTO_HIDE_THRESHOLD = 10;
    public static final int MIN_AUTO_HIDE_THRESHOLD = 3;
    public static final int MAX_AUTO_HIDE_THRESHOLD = 100;

    @Id
    private Long id;

    /** 신고 누적 자동 숨김을 켰는지. 기본 꺼짐 */
    @Column(name = "auto_hide_enabled", nullable = false)
    private boolean autoHideEnabled;

    /** 신고를 저장한 뒤 처리 대기 신고가 이 수 이상이면 자동으로 숨긴다 */
    @Column(name = "auto_hide_threshold", nullable = false)
    private int autoHideThreshold;

    private LocalDateTime updatedAt;

    private AccuseSetting(boolean autoHideEnabled, int autoHideThreshold, LocalDateTime now) {
        this.id = SINGLE_ID;
        this.autoHideEnabled = autoHideEnabled;
        this.autoHideThreshold = autoHideThreshold;
        this.updatedAt = now;
    }

    /** 기준 수는 호출하는 쪽(서비스)이 범위를 확인한 값이다 */
    public static AccuseSetting create(boolean autoHideEnabled, int autoHideThreshold, LocalDateTime now) {
        return new AccuseSetting(autoHideEnabled, autoHideThreshold, now);
    }

    /** 저장된 행이 없을 때 쓰는 기본값(꺼짐, 기준 10). 저장하지 않는다 */
    public static AccuseSetting defaults() {
        return new AccuseSetting(false, DEFAULT_AUTO_HIDE_THRESHOLD, null);
    }

    public void changeAutoHide(boolean enabled, int threshold, LocalDateTime now) {
        this.autoHideEnabled = enabled;
        this.autoHideThreshold = threshold;
        this.updatedAt = now;
    }
}
