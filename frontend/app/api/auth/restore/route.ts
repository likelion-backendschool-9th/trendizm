// 탈퇴 취소(복구) 후 로그인. 본문과 응답은 로그인과 같다({ email, password, rememberMe } → LoginMember, 토큰은 쿠키로 저장).
import type { NextRequest } from "next/server";
import { crossSiteForbidden, forwardLogin, isCrossSiteWrite } from "@/lib/api/bff";

export async function POST(request: NextRequest) {
  if (isCrossSiteWrite(request)) {
    return crossSiteForbidden();
  }
  return forwardLogin("/api/auth/restore", await request.text());
}
