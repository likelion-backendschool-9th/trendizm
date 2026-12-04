// 비밀번호 찾기의 새 비밀번호 저장(메일 링크). 성공하면 모든 기기에서 로그아웃되므로,
// 이 브라우저에 로그인이 남아 있었다면 쿠키도 지운다(forwardAndLogout 참고). 링크 요청(/api/auth/password-reset)은 catch-all 프록시로 간다.
import type { NextRequest } from "next/server";
import { forwardAndLogout } from "@/lib/api/bff";

export function POST(request: NextRequest) {
  return forwardAndLogout(request, "POST", "/api/auth/password-reset/confirm");
}
