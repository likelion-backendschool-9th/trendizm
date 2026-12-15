package com.trendizm.backend.accuse.application.dto;

import com.trendizm.backend.accuse.domain.entity.AccuseSetting;

/**
 * 신고 누적 자동 숨김 설정(#210). 관리자 화면이 켜기·끄기와 기준 수를 보이고 바꾼다.
 * minThreshold·maxThreshold는 기준 수로 고를 수 있는 범위다
 */
public record AdminAccusesAutoHideResponse(boolean autoHideEnabled, int autoHideThreshold, int minThreshold, int maxThreshold) {

    public static AdminAccusesAutoHideResponse from(AccuseSetting setting) {
        return new AdminAccusesAutoHideResponse(setting.isAutoHideEnabled(), setting.getAutoHideThreshold(),
                AccuseSetting.MIN_AUTO_HIDE_THRESHOLD, AccuseSetting.MAX_AUTO_HIDE_THRESHOLD);
    }
}
