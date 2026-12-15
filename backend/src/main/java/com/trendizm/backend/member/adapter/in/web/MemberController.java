package com.trendizm.backend.member.adapter.in.web;

import com.trendizm.backend.member.adapter.in.web.dto.UpdateFurtherRequest;
import com.trendizm.backend.member.adapter.in.web.dto.UpdateProfileRequest;
import com.trendizm.backend.member.application.dto.MembersMeFurtherResponse;
import com.trendizm.backend.member.application.dto.MembersMeResponse;
import com.trendizm.backend.member.application.dto.command.UpdateProfileCommand;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 마이페이지 내 정보(3.6·3.7)와 사용자화 정보(3.5, /signup/further). 모두 로그인 필요.
 * 비밀번호 변경·탈퇴는 auth(/api/auth/password, /api/auth/withdraw)에 있다.
 */
@RestController
@RequestMapping("/api/members/me")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final MemberFurtherService furtherService;

    @GetMapping
    public MembersMeResponse getProfile(@AuthenticationPrincipal(expression = "id") Long userId) {
        return memberService.getProfile(userId);
    }

    /** 닉네임·수신 설정 수정. 보낸 항목만 바꾸고 바뀐 내 정보를 돌려준다 */
    @PatchMapping
    public MembersMeResponse updateProfile(@AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody UpdateProfileRequest request) {
        return memberService.updateProfile(userId,
                new UpdateProfileCommand(request.nickname(), request.notificationEnabled(), request.marketingAgreed()));
    }

    /** 사용자화 정보 질문 전체와 내가 고른 선택지 */
    @GetMapping("/further")
    public MembersMeFurtherResponse getFurther(@AuthenticationPrincipal(expression = "id") Long userId) {
        return furtherService.getFurther(userId);
    }

    /** 내 사용자화 정보를 보낸 선택지로 바꾼다. 바뀐 결과를 돌려준다 */
    @PutMapping("/further")
    public MembersMeFurtherResponse updateFurther(@AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody UpdateFurtherRequest request) {
        return furtherService.saveFurther(userId, request.optionIds());
    }
}
