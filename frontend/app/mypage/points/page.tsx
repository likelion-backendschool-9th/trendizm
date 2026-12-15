import type { Metadata } from "next";
import { connection } from "next/server";
import { Suspense } from "react";
import PointsView from "@/app/mypage/points/_components/PointsView";
import { readPaymentConfig } from "@/app/mypage/points/_lib/paymentConfig";

// 와이어프레임: 포인트 내역 (mypage/points). 로그인이 필요하다(proxy.ts).
// 마이페이지에서 이 화면만 모양이 다르다: 보라색 잔액 카드 + 충전 카드를 나란히 두고, 그 아래에 거래 내역 목록.
// 색·모서리는 styles/tokens.css의 --c-* 토큰, 배치는 page.module.css에 있다. 경로와 왼쪽 메뉴는 마이페이지 공통 틀(MypageShell)이 그린다.
// 잔액·내역·충전은 PointsView(클라이언트)가 부른다. 포트원 상점 ID·채널 키만 여기서 요청할 때 읽어 넘긴다(_lib/paymentConfig).

export const metadata: Metadata = {
  title: "포인트 내역",
};

export default function PointsPage() {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      <Points />
    </Suspense>
  );
}

async function Points() {
  // 환경 변수를 빌드할 때가 아니라 요청할 때 읽는다(운영 이미지는 키 없이 빌드된다)
  await connection();
  return <PointsView payment={readPaymentConfig()} />;
}
