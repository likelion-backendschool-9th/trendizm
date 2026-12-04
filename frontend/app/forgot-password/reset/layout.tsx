import type { Metadata } from "next";
import type { ReactNode } from "react";

// 이 화면의 주소에는 재설정 토큰(?token=)이 들어 있다. 다른 곳으로 이동할 때 주소가 Referer로 나가지 않게 하고,
// 검색 엔진에 올라가지 않게 한다.
export const metadata: Metadata = {
  title: "새 비밀번호 설정",
  referrer: "no-referrer",
  robots: { index: false, follow: false },
};

export default function ResetPasswordLayout({ children }: { children: ReactNode }) {
  return children;
}
