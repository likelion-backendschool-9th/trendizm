package com.trendizm.backend.point.domain.enums;

/** 받은 포인트 묶음의 종류. point_lots.kind에 이름 그대로 저장한다 */
public enum PointLotKind {
    /** 충전으로 받은 포인트. 기한이 없고, 남은 만큼 환불할 수 있다 */
    PAID,
    /** 열람 적립·후기 보상으로 받은 무료 포인트. 받은 뒤 1년이 지나면 소멸하고 환불하지 않는다 */
    FREE
}
