package com.trendizm.backend.member.adapter.in.web;

import com.trendizm.backend.member.adapter.in.web.dto.UpdateProfileRequest;
import com.trendizm.backend.member.application.dto.MemberProfileResponse;
import com.trendizm.backend.member.application.dto.UpdateProfileCommand;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 마이페이지 내 정보(3.6·3.7). 모두 로그인 필요.
 * 비밀번호 변경·탈퇴는 auth(/api/auth/password, /api/auth/withdraw)에 있다.
 */
@RestController
@RequestMapping("/api/members/me")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @GetMapping
    public MemberProfileResponse getProfile(@AuthenticationPrincipal(expression = "id") Long userId) {
        return memberService.getProfile(userId);
    }

    /** 닉네임·수신 설정 수정. 보낸 항목만 바꾸고 바뀐 내 정보를 돌려준다 */
    @PatchMapping
    public MemberProfileResponse updateProfile(@AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody UpdateProfileRequest request) {
        return memberService.updateProfile(userId,
                new UpdateProfileCommand(request.nickname(), request.notificationEnabled(), request.marketingAgreed()));
    }
}
