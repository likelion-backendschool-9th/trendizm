package com.trendizm.backend.save.application.dto;

import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import java.util.Objects;

/** 저장·해제·저장 여부를 물을 대상. userId는 로그인한 회원이고, 저장 여부 조회에서는 비로그인이면 null이다 */
public record SaveTarget(Long userId, SaveTargetContent targetContent, Long targetId) {

    public SaveTarget {
        Objects.requireNonNull(targetContent, "targetContent");
        Objects.requireNonNull(targetId, "targetId");
    }
}
