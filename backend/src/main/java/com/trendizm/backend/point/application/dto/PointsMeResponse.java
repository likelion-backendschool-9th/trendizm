package com.trendizm.backend.point.application.dto;

import com.trendizm.backend.point.domain.entity.PointWallet;

/** 보유 포인트. 예: { "balance": 1200 } */
public record PointsMeResponse(int balance) {

    public static PointsMeResponse from(PointWallet wallet) {
        return new PointsMeResponse(wallet.getBalance());
    }

    /** 아직 지갑이 없는 회원 */
    public static PointsMeResponse empty() {
        return new PointsMeResponse(0);
    }
}
