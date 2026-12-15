package com.trendizm.backend.member.application.dto;

import com.trendizm.backend.member.domain.entity.MemberSanction;
import java.time.LocalDateTime;

/** 지금 걸려 있는 이용 제한. 제한된 회원에게 보여 줄 내용이다. endsAt이 null이면 영구, detail은 없으면 null */
public record MemberSuspensionResponse(LocalDateTime endsAt, String reason, String detail) {

    public static MemberSuspensionResponse from(MemberSanction sanction) {
        return new MemberSuspensionResponse(sanction.getEndsAt(), sanction.getReason().getLabel(), sanction.getDetail());
    }
}
