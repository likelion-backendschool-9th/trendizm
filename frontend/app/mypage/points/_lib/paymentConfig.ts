// 서버 컴포넌트 전용. 포트원 상점 ID와 채널 키를 요청할 때 서버 환경 변수에서 읽는다.
// NEXT_PUBLIC_ 값은 빌드할 때 코드에 박히는데, 운영 이미지는 CI에서 키 없이 빌드하므로 그 방식으로는 운영에 값이 들어가지 않는다.
// 그래서 운영은 compose.prod.yaml frontend의 environment(서버 .env의 PG_*)로, 로컬은 frontend/.env.local로 넘기고,
// 페이지가 요청마다 읽어 화면(PointsView)에 props로 준다. 둘 다 결제창을 열 때 브라우저로 가는 공개 값이다.

import type { PaymentConfig, PaymentMethodOption } from "./types";

export function readPaymentConfig(): PaymentConfig {
  const candidates: (Omit<PaymentMethodOption, "channelKey"> & { channelKey: string | undefined })[] = [
    { value: "card", label: "신용·체크카드", payMethod: "CARD", channelKey: process.env.PG_TOSSPAYMENT_CHANNEL_KEY },
    {
      value: "kakaopay",
      label: "카카오페이",
      payMethod: "EASY_PAY",
      easyPayProvider: "KAKAOPAY",
      channelKey: process.env.PG_KAKAOPAY_CHANNEL_KEY,
    },
    {
      value: "tosspay",
      label: "토스페이",
      payMethod: "EASY_PAY",
      easyPayProvider: "TOSSPAY",
      channelKey: process.env.PG_TOSSPAY_CHANNEL_KEY,
    },
    // 페이코는 넣지 않는다. 포트원 V2 결제창이 이 채널을 "PAYCO 에 대해 지원하지 않는 기능"으로 거절한다(EASY_PAY·CARD 모두, 2026-12-04 확인)
  ];
  return {
    storeId: process.env.PG_PORTONE_STORE_ID?.trim() ?? "",
    methods: candidates
      .filter((method) => method.channelKey?.trim())
      .map((method) => ({ ...method, channelKey: method.channelKey!.trim() })),
  };
}
