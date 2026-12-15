package com.trendizm.backend.aianalysis.application.port.out.external;

import java.time.LocalDate;

/** AI 검토의 하루 호출 수. 구현체는 adapter/out/redis/RedisAnalysisQuotaStore */
public interface AnalysisQuotaStore {

    /** 그날 검토 수를 하나 쓴다. 이미 limit만큼 썼으면 쓰지 않고 false */
    boolean use(LocalDate day, int limit);

    /** 쓴 검토 수를 하나 돌려준다(AI를 부르기 전에 멈췄을 때). 0 아래로는 내려가지 않는다 */
    void refund(LocalDate day);
}
