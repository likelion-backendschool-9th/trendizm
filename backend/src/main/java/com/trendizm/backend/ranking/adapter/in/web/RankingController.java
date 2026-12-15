package com.trendizm.backend.ranking.adapter.in.web;

import com.trendizm.backend.ranking.application.dto.RankingsResponse;
import com.trendizm.backend.ranking.application.dto.RankingsTabsResponse;
import com.trendizm.backend.ranking.application.port.RankingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 트렌드 순위 조회 (WBS 5.4). 조회(GET)는 로그인 없이 허용한다 (auth/adapter/out/security/SecurityConfig).
 * 순위는 수집 스케줄러(5.2)가 저장하므로 등록·수정·삭제 API는 두지 않는다.
 */
@RestController
@RequestMapping("/api/rankings")
@RequiredArgsConstructor
public class RankingController {

    private final RankingService rankingService;

    /**
     * 플랫폼·카테고리의 가장 최근 스냅샷. 예: GET /api/rankings?platform=instagram&amp;category=challenge
     * platform과 category는 slug(GET /api/rankings/tabs)다. 없는 값이면 404
     */
    @GetMapping
    public RankingsResponse getRankings(@RequestParam String platform, @RequestParam String category) {
        return rankingService.getLatestSnapshot(platform, category);
    }

    /**
     * 순위 화면의 탭. 예: GET /api/rankings/tabs?platform=instagram
     * 플랫폼(slug·label)은 늘 전체를 준다. 카테고리(id·slug·title)는 플랫폼마다 따로 있어서 platform을 주면 그 플랫폼의 것을 주고,
     * 주지 않으면 빈 목록이다(플랫폼을 고르기 전 화면이 첫 플랫폼을 알 때 쓴다). 카테고리가 없는 플랫폼도 빈 목록이다.
     * 없는 platform이면 404 RANKING_PLATFORM_NOT_FOUND.
     * 화면은 이 목록으로 플랫폼·카테고리 메뉴를 만들고, 순위 조회에는 두 slug를 쓴다
     */
    @GetMapping("/tabs")
    public RankingsTabsResponse getTabs(@RequestParam(required = false) String platform) {
        return rankingService.getTabs(platform);
    }
}
