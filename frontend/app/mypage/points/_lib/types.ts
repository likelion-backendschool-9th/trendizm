// 포인트 화면에서 쓰는 API 응답 타입과 화면용 값.

/** GET /api/points/me */
export type PointBalance = { balance: number };

/** 백엔드 point.domain.enums.PointType */
export type PointType = "CHARGE" | "UNLOCK" | "EARN" | "REWARD" | "REFUND" | "REFUND_CANCEL" | "EXPIRE";

/** GET /api/points 의 한 줄. amount는 적립 +, 차감 - */
export type PointHistory = {
  id: number;
  type: PointType;
  amount: number;
  balanceAfter: number;
  createdAt: string;
};

/** POST /api/points/charges, /api/points/charges/confirm */
export type PointCharge = {
  id: number;
  orderId: string;
  orderName: string;
  amount: number;
  status: "READY" | "PAID" | "FAILED" | "REFUNDED";
  createdAt: string;
  approvedAt: string | null;
  /** 환불한 금액. 0이면 환불하지 않았다 */
  refundedAmount: number;
  refundedAt: string | null;
};

/**
 * GET /api/points/charges/refundable 의 한 줄. 그 충전에서 쓰고 남은 만큼만 환불한다.
 * refundableAmount는 받은 시점의 값이라, 그 뒤 포인트를 쓰면 실제 환불은 더 적을 수 있다(그래서 화면은 "최대"로 보여 준다)
 */
export type RefundableCharge = {
  id: number;
  orderName: string;
  amount: number;
  refundableAmount: number;
  approvedAt: string;
  /** 이때까지(결제 확인 후 7일) 직접 환불할 수 있다 */
  refundableUntil: string;
};

/** 결제 수단 하나. 포트원 채널 키가 설정된 것만 화면에 보인다 */
export type PaymentMethodOption = {
  value: string;
  label: string;
  channelKey: string;
  payMethod: "CARD" | "EASY_PAY";
  easyPayProvider?: "KAKAOPAY" | "TOSSPAY";
};

/** 포트원 결제창에 넘길 값. 상점 ID와 채널 키는 브라우저에 공개되는 값이다(비밀값 아님) */
export type PaymentConfig = {
  storeId: string;
  methods: PaymentMethodOption[];
};

/** 거래 내역 걸러 보기. 주소의 ?type= 값(소문자)과 API의 type 값 */
export const HISTORY_FILTERS = [
  { slug: "all", api: "ALL", label: "전체" },
  { slug: "earn", api: "EARN", label: "적립" },
  { slug: "use", api: "USE", label: "사용" },
  { slug: "charge", api: "CHARGE", label: "충전" },
] as const;

/** 내역 종류별 화면 이름과 설명. kind는 page.module.css의 data-kind(색) 값이다 */
export const HISTORY_LABELS: Record<PointType, { kind: "적립" | "사용" | "충전"; tag: string; description: string }> = {
  CHARGE: { kind: "충전", tag: "충전", description: "포인트 충전" },
  UNLOCK: { kind: "사용", tag: "사용", description: "추천 아이템 열람" },
  EARN: { kind: "적립", tag: "적립", description: "내 추천 아이템 열람 적립" },
  REWARD: { kind: "적립", tag: "적립", description: "후기 작성 보상" },
  // 환불은 충전 탭에 나오므로(백엔드 CHARGE 필터가 CHARGE·REFUND) 충전 색을 쓴다. 금액은 −로 보인다
  REFUND: { kind: "충전", tag: "환불", description: "충전 환불" },
  // 결제사가 환불을 거절해 환불로 뺀 포인트를 되돌린 줄(+)
  REFUND_CANCEL: { kind: "충전", tag: "환불 취소", description: "충전 환불 취소" },
  EXPIRE: { kind: "사용", tag: "소멸", description: "적립 포인트 소멸(1년 경과)" },
};

/** 충전 금액 규칙. 백엔드 PointChargeServiceImpl과 같다 */
export const CHARGE_RULE = { min: 1_000, max: 100_000, unit: 1_000 } as const;
