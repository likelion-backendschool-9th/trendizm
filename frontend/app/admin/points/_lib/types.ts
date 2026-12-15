/** GET /api/admin/points/stats */
export type AdminPointStats = {
  monthlyChargeAmount: number;
  monthlyRefundAmount: number;
  refundingCount: number;
  cancelRequiredCount: number;
};

/** GET /api/admin/points/charges 목록의 충전 하나 */
export type AdminPointCharge = {
  id: number;
  orderId: string;
  nickname: string;
  amount: number;
  approvedAt: string | null;
  paymentStatus: string;
  grantStatus: string;
  refunding: boolean;
};

/** GET /api/admin/points/charges/{id} */
export type AdminPointChargeDetail = AdminPointCharge & {
  email: string;
  refundedAmount: number;
  refundedAt: string | null;
  refundReason: string | null;
  refundedBy: number | null;
  refundedByNickname: string | null;
  /** 포트원에 연결하지 못해 알 수 없으면 null */
  refundableAmount: number | null;
};

/** 목록·상세에 보이는 상태 글자. 지급 안 됨은 취소 필요와 취소됨을 나눈다 */
export function chargeStatusLabel(charge: {
  paymentStatus: string;
  grantStatus: string;
  refunding: boolean;
}): string {
  if (charge.refunding) {
    return "환불 중";
  }
  if (charge.grantStatus === "GRANTED") {
    return "지급됨";
  }
  if (charge.grantStatus === "REFUNDED") {
    return "환불됨";
  }
  if (charge.grantStatus === "NOT_GRANTED") {
    return charge.paymentStatus === "PAID" ? "취소 필요" : "취소됨";
  }
  // 결제는 됐고 포인트 지급만 아직인 짧은 순간(PENDING). 결제 대기(READY)는 목록에 나오지 않는다
  return "지급 대기";
}

const PAYMENT_STATUS_LABELS: Record<string, string> = {
  READY: "결제 대기",
  PAID: "결제 완료",
  CANCELLED: "취소됨",
  PARTIAL_CANCELLED: "부분 취소",
};

/** 결제 상태(백엔드 PaymentStatus) 이름. 모르는 값이면 그대로 보인다 */
export function paymentStatusLabel(status: string): string {
  return PAYMENT_STATUS_LABELS[status] ?? status;
}

/** 상세 버튼. 그 밖에는 환불을 끄고 둔다 */
export function chargeAction(charge: {
  paymentStatus: string;
  grantStatus: string;
  refunding: boolean;
}): { label: string; kind: "refund" | "void" | "resolve" | "none" } {
  if (charge.refunding) {
    return { label: "포트원 다시 확인", kind: "resolve" };
  }
  if (charge.paymentStatus === "PAID" && charge.grantStatus === "NOT_GRANTED") {
    return { label: "결제 취소", kind: "void" };
  }
  if (charge.grantStatus === "GRANTED") {
    return { label: "환불", kind: "refund" };
  }
  if (charge.grantStatus === "NOT_GRANTED") {
    return { label: "결제 취소", kind: "none" };
  }
  return { label: "환불", kind: "none" };
}
