// 회원 탈퇴. 성공하면 모든 기기에서 로그아웃되므로 이 기기의 쿠키도 지운다(forwardAndLogout 참고).
// 30일 안에는 로그인 화면에서 복구할 수 있다.
import type { NextRequest } from "next/server";
import { forwardAndLogout } from "@/lib/api/bff";

export function POST(request: NextRequest) {
  return forwardAndLogout(request, "POST", "/api/auth/withdraw");
}
