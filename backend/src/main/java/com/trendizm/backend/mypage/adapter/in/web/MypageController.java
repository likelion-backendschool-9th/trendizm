package com.trendizm.backend.mypage.adapter.in.web;

import com.trendizm.backend.mypage.application.dto.MypageResponse;
import com.trendizm.backend.mypage.application.port.MypageService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 마이페이지. 로그인이 필요하다 */
@RestController
@RequestMapping("/api/mypage")
@RequiredArgsConstructor
public class MypageController {

    private final MypageService mypageService;

    /** 활동 요약: 보유 포인트, 작성한 댓글 수 */
    @GetMapping
    public MypageResponse getSummary(@AuthenticationPrincipal(expression = "id") Long userId) {
        return mypageService.getSummary(userId);
    }
}
