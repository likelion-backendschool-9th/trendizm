package com.trendizm.backend.activity.adapter.in.web;

import com.trendizm.backend.activity.application.dto.ActivityPopularSearchesResponse;
import com.trendizm.backend.activity.application.port.ActivityService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 인기 검색어(#194). 로그인 없이 조회한다(메인·사이드바) */
@RestController
@RequestMapping("/api/activity/popular-searches")
@RequiredArgsConstructor
public class PopularSearchController {

    private final ActivityService activityService;

    /** 최근 24시간 인기 검색어 최대 5개와 순위 변화. 예: GET /api/activity/popular-searches */
    @GetMapping
    public List<ActivityPopularSearchesResponse> getPopularSearches() {
        return activityService.getPopularSearches();
    }
}
