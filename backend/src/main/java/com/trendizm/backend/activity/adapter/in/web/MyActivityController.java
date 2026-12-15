package com.trendizm.backend.activity.adapter.in.web;

import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.lookup.application.dto.ActivityMeRecentMemesResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 내 활동(#194). 로그인이 필요하다 */
@RestController
@RequestMapping("/api/activity/me")
@RequiredArgsConstructor
public class MyActivityController {

    private final ActivityService activityService;

    /** 최근 본 밈(최신순, 같은 문서는 한 번). 예: GET /api/activity/me/recent-memes?size=5 */
    @GetMapping("/recent-memes")
    public List<ActivityMeRecentMemesResponse> getRecentMemes(
            @AuthenticationPrincipal(expression = "id") Long userId,
            @RequestParam(defaultValue = "5")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 20, message = "size는 20 이하여야 합니다.") int size) {
        return activityService.getRecentMemes(userId, size);
    }
}
