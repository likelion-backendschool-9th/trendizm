package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.lookup.application.dto.MemeAdminStatsResponse;

/**
 * 관리자 밈 등록 관리의 문서 수. total·visible·hidden은 lookup의 MemeAdminStatsResponse와 같고,
 * aiToCheck는 AI가 표시했고 관리자가 아직 확인하지 않은 문서 수("AI 확인 필요" 탭)다
 */
public record AdminMemesStatsResponse(long total, long visible, long hidden, long aiToCheck) {

    public static AdminMemesStatsResponse of(MemeAdminStatsResponse stats, long aiToCheck) {
        return new AdminMemesStatsResponse(stats.total(), stats.visible(), stats.hidden(), aiToCheck);
    }
}
