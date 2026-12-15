package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.port.AdminFeedService;
import com.trendizm.backend.admin.application.port.in.lib.AdminSearchKeyword;
import com.trendizm.backend.feed.application.dto.AdminFeedVisibilityResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.feed.application.port.FeedAdminService;
import com.trendizm.backend.global.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminFeedServiceImpl implements AdminFeedService {

    private final FeedAdminService feedAdminService;

    @Override
    public PageResponse<AdminFeedsResponse> getFeeds(String status, String format, String platform, String query,
                                                     String sort, int page, int size) {
        return feedAdminService.getFeeds(status, format, platform, AdminSearchKeyword.strip(query), sort, page, size);
    }

    @Override
    public AdminFeedsStatsResponse getStats() {
        return feedAdminService.getStats();
    }

    @Override
    @Transactional
    public AdminFeedVisibilityResponse changeVisibility(Long feedId, boolean hidden) {
        return feedAdminService.changeVisibility(feedId, hidden);
    }
}
