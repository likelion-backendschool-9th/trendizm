// 비밀번호 변경. 성공하면 모든 기기에서 로그아웃되므로 이 기기의 쿠키도 지운다(forwardAndLogout 참고).
import type { NextRequest } from "next/server";
import { forwardAndLogout } from "@/lib/api/bff";

export function PATCH(request: NextRequest) {
  return forwardAndLogout(request, "PATCH", "/api/auth/password");
}
