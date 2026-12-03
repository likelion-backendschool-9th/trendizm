package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminStats;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummary;

/** 관리자 밈 등록 관리. 조회는 lookup의 MemeAdminService가 한다. 숨김·경고는 AdminModerationService */
public interface AdminMemeService {

    /** 조건은 MemeAdminService.getMemes와 같다 */
    PageResponse<MemeAdminSummary> getMemes(String status, String keyword, int page, int size);

    MemeAdminStats getStats();
}
