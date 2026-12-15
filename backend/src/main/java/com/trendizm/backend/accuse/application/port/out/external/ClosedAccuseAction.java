package com.trendizm.backend.accuse.application.port.out.external;

import com.trendizm.backend.accuse.domain.enums.AccuseCloseAction;
import java.time.LocalDateTime;

/** 대상에 한 처리 하나 (묶음 조회 결과). 처리 결과를 남기기 전에 닫힌 신고면 closeAction이 null */
public record ClosedAccuseAction(String target, Long targetId, LocalDateTime closedAt, AccuseCloseAction closeAction) {
}
