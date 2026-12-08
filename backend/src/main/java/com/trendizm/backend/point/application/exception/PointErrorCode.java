package com.trendizm.backend.point.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 포인트 도메인 에러. 예: throw new BusinessException(PointErrorCode.INSUFFICIENT_POINT_BALANCE); */
public enum PointErrorCode implements ErrorCode {

    INSUFFICIENT_POINT_BALANCE(HttpStatus.CONFLICT, "포인트가 부족합니다."),
    /** 같은 열람 id로 이미 결제한 경우 */
    POINT_ALREADY_PAID(HttpStatus.CONFLICT, "이미 결제한 열람입니다."),
    /** 충전 금액이 범위 밖이거나 단위에 맞지 않는 경우 */
    POINT_CHARGE_INVALID_AMOUNT(HttpStatus.BAD_REQUEST, "충전 금액은 1,000원부터 100,000원까지 1,000원 단위로 입력해 주세요."),
    /** 관리자 충전 목록 필터가 all·granted·refunding·refunded·not_granted가 아님 */
    POINT_CHARGE_FILTER_INVALID(HttpStatus.BAD_REQUEST,
            "충전 필터는 all, granted, refunding, refunded, not_granted 중 하나여야 합니다."),
    /** 없는 주문이거나 다른 회원의 주문인 경우 */
    POINT_CHARGE_NOT_FOUND(HttpStatus.NOT_FOUND, "충전 주문을 찾을 수 없습니다."),
    /** PG에서 아직 결제가 끝나지 않은 경우. 잠시 뒤 다시 확인하거나 웹훅으로 지급된다 */
    POINT_CHARGE_NOT_PAID(HttpStatus.CONFLICT, "결제가 아직 완료되지 않았습니다."),
    /** 결제 실패·취소이거나 결제 금액이 주문과 달라 지급하지 않은 경우 */
    POINT_CHARGE_FAILED(HttpStatus.CONFLICT, "결제가 완료되지 않아 포인트를 지급하지 않았습니다."),
    /** PG 설정이 없거나 PG에 연결하지 못한 경우 */
    POINT_PG_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "결제 서버에 연결할 수 없습니다. 잠시 뒤 다시 시도해 주세요."),
    /** 웹훅 서명이 틀리거나 너무 오래된 경우 */
    POINT_WEBHOOK_INVALID(HttpStatus.BAD_REQUEST, "웹훅 서명이 올바르지 않습니다."),
    /** 결제하지 않았거나 이미 환불했거나 환불 중인 충전 */
    POINT_REFUND_NOT_ALLOWED(HttpStatus.CONFLICT, "환불할 수 없는 충전입니다."),
    /** 관리자 환불 사유가 비었거나 200자를 넘거나 제어 문자가 있는 경우 */
    POINT_REFUND_REASON_INVALID(HttpStatus.BAD_REQUEST, "환불 사유를 200자 이내로 입력해 주세요."),
    /** 사용자 환불 기간(결제 후 7일)이 지난 경우 */
    POINT_REFUND_PERIOD_EXPIRED(HttpStatus.CONFLICT, "결제 후 7일이 지나 환불할 수 없습니다."),
    /** 그 충전에서 받은 포인트를 모두 써서 환불할 금액이 없는 경우 */
    POINT_REFUND_NOTHING(HttpStatus.CONFLICT, "환불할 수 있는 남은 포인트가 없습니다."),
    /** PG가 결제 취소를 거절한 경우. 포인트는 되돌린다 */
    POINT_REFUND_REJECTED(HttpStatus.CONFLICT, "결제사에서 환불을 처리하지 못했습니다. 잠시 뒤 다시 시도해 주세요."),
    /**
     * PG가 이미 취소된 결제라고 알린 경우(누가 먼저 취소했거나 앞선 취소가 성공했는데 응답만 받지 못함).
     * 서비스가 PG에 다시 조회해 마무리·되돌리기·환불 중으로 바꾸므로 화면까지 가지 않는다
     */
    POINT_REFUND_ALREADY_CANCELLED(HttpStatus.CONFLICT, "이미 취소된 결제입니다.");

    private final HttpStatus status;
    private final String message;

    PointErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
