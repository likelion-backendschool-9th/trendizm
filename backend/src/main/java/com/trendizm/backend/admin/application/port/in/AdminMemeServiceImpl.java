package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminStats;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummary;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMemeServiceImpl implements AdminMemeService {

    private final MemeAdminService memeAdminService;

    @Override
    public PageResponse<MemeAdminSummary> getMemes(String status, String keyword, int page, int size) {
        return memeAdminService.getMemes(status, keyword, page, size);
    }

    @Override
    public MemeAdminStats getStats() {
        return memeAdminService.getStats();
    }
}
