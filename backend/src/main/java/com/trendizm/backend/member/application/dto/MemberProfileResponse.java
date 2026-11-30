package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.Member;
import java.time.LocalDateTime;

/**
 * 마이페이지 내 정보. 본인에게만 내려 준다(이메일 포함).
 *
 * @param joinedAt 가입 시각
 * @param notificationEnabled 서비스 알림(종 아이콘 알림) 받기
 * @param marketingAgreed 마케팅 정보 받기
 */
public record MemberProfileResponse(
        String email,
        String nickname,
        LocalDateTime joinedAt,
        boolean notificationEnabled,
        boolean marketingAgreed
) {

    public static MemberProfileResponse from(Member member) {
        return new MemberProfileResponse(member.getEmail(), member.getNickname(), member.getCreatedAt(),
                member.isNotify(), member.isMarketingAgreed());
    }
}
