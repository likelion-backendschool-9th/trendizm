package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.FeedAdminSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedAdminService;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedAdminServiceImpl implements FeedAdminService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final FeedRepository feedRepository;

    @Override
    public PageResponse<FeedAdminSummary> getFeeds(Boolean hidden, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, LATEST_FIRST);
        Page<Feed> feeds = hidden == null
                ? feedRepository.findAll(pageable)
                : feedRepository.findByStatus(hidden ? FeedStatus.HIDDEN : FeedStatus.PUBLIC, pageable);
        return PageResponse.from(feeds, FeedAdminSummary::from);
    }

    /** 변경 감지로 저장한다 */
    @Override
    @Transactional
    public FeedAdminSummary changeVisibility(Long feedId, boolean hidden) {
        Feed feed = feedRepository.findById(feedId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND));
        if (hidden) {
            feed.hide();
        } else {
            feed.show();
        }
        return FeedAdminSummary.from(feed);
    }
}
