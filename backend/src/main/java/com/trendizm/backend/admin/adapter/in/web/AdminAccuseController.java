package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import com.trendizm.backend.admin.adapter.in.web.dto.ChangeAutoHideRequest;
import com.trendizm.backend.admin.application.dto.AdminAccuseResponse;
import com.trendizm.backend.admin.application.dto.AdminAccusesResponse;
import com.trendizm.backend.admin.application.port.AdminAccuseService;
import com.trendizm.backend.global.response.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 신고 내역. /api/admin/**은 ADMIN만 쓸 수 있다 (auth/adapter/out/security/SecurityConfig).
 * type은 memes, meme-interpretations, meme-comments, item-questions, item-recommendations, item-comments,
 * rating-reviews 중 하나, status는 open(처리 대기, 기본)·closed(처리됨)다.
 */
@RestController
@RequestMapping("/api/admin/accuses")
@RequiredArgsConstructor
public class AdminAccuseController {

    private final AdminAccuseService accuseService;

    /**
     * 신고 내역. 여러 종류를 한 목록으로 본다(화면의 "전체" 필터).
     * 예: GET /api/admin/accuses?types=memes,meme-interpretations,item-questions&amp;status=open&amp;page=0&amp;size=20
     * 처리됨(closed)은 최근 days일(기본 90) 안에 처리된 대상만 준다. 더 오래된 처리는 days를 늘려서 본다.
     */
    @GetMapping
    public PageResponse<AdminAccusesResponse> getAccuses(
            @RequestParam List<String> types,
            @RequestParam(defaultValue = "open") String status,
            @RequestParam(defaultValue = "90")
            @Min(value = 1, message = "days는 1 이상이어야 합니다.")
            @Max(value = 3650, message = "days는 3650 이하여야 합니다.") int days,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return accuseService.getAccuses(types, status, days, page, size);
    }

    /** 대상 하나의 신고 내용. 예: GET /api/admin/accuses/meme-comments/9?status=open */
    @GetMapping("/{type}/{targetId}")
    public List<AdminAccuseResponse> getAccuseDetails(@PathVariable String type, @PathVariable Long targetId,
                                                      @RequestParam(defaultValue = "open") String status) {
        return accuseService.getAccuseDetails(type, targetId, status);
    }

    /** 신고 기각. 대상은 그대로 두고 대기 신고만 닫는다. 예: POST /api/admin/accuses/memes/3/dismiss */
    @PostMapping("/{type}/{targetId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@PathVariable String type, @PathVariable Long targetId) {
        accuseService.dismiss(type, targetId);
    }

    /** 신고 누적 자동 숨김 설정(#210). 예: GET /api/admin/accuses/auto-hide */
    @GetMapping("/auto-hide")
    public AdminAccusesAutoHideResponse getAutoHideSetting() {
        return accuseService.getAutoHideSetting();
    }

    /**
     * 신고 누적 자동 숨김을 켜고 끄고 기준 수를 바꾼다. 켜 두면 처리 대기 신고가 기준 수 이상인 글을 신고가 들어올 때 자동으로 숨긴다.
     * 예: PUT /api/admin/accuses/auto-hide { "enabled": true, "threshold": 10 }
     */
    @PutMapping("/auto-hide")
    public AdminAccusesAutoHideResponse changeAutoHideSetting(@Valid @RequestBody ChangeAutoHideRequest request) {
        return accuseService.changeAutoHideSetting(request.enabled(), request.threshold());
    }

    /**
     * 자동 숨김을 위반으로 확정한다. 그 대상의 자동 숨김 신고를 숨김으로 바꿔 조치 수에 넣는다.
     * 글은 다시 숨기지 않는다. 예: POST /api/admin/accuses/memes/3/confirm-auto-hide
     */
    @PostMapping("/{type}/{targetId}/confirm-auto-hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmAutoHide(@PathVariable String type, @PathVariable Long targetId) {
        accuseService.confirmAutoHide(type, targetId);
    }
}
