// 회원 탈퇴. access_token 쿠키를 Bearer 헤더로 바꿔 백엔드에 보내고, 성공(204)하면 두 쿠키를 지운다.
// 백엔드는 탈퇴 전에 로그인한 모든 기기의 재발급을 막는다. 30일 안에는 로그인 화면에서 복구할 수 있다.
// catch-all 프록시([...path])는 쿠키를 건드리지 않아서 이 경로를 따로 둔다.
// 실패하면 백엔드의 상태 코드와 { code, message } 본문을 그대로 돌려준다(쿠키는 그대로 둔다).
import { NextResponse, type NextRequest } from "next/server";
import {
  ACCESS_TOKEN_COOKIE,
  BACKEND_URL,
  backendUnavailable,
  clearAuthCookies,
  crossSiteForbidden,
  isCrossSiteWrite,
} from "@/lib/api/bff";

export async function POST(request: NextRequest) {
  if (isCrossSiteWrite(request)) {
    return crossSiteForbidden();
  }
  const headers = new Headers({ "Content-Type": "application/json", Accept: "application/json" });
  const accessToken = request.cookies.get(ACCESS_TOKEN_COOKIE)?.value;
  if (accessToken) {
    headers.set("Authorization", `Bearer ${accessToken}`);
  }

  let backendResponse: Response;
  try {
    backendResponse = await fetch(`${BACKEND_URL}/api/auth/withdraw`, {
      method: "POST",
      headers,
      body: await request.text(),
      cache: "no-store",
    });
  } catch {
    return backendUnavailable();
  }

  if (!backendResponse.ok) {
    return new NextResponse(await backendResponse.text(), {
      status: backendResponse.status,
      headers: { "Content-Type": backendResponse.headers.get("Content-Type") ?? "application/json" },
    });
  }
  const response = new NextResponse(null, { status: 204 });
  clearAuthCookies(response);
  return response;
}
