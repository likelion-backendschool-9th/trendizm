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
  refundableAmount: number;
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
  return "결제 대기";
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
