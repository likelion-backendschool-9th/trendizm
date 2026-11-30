// 비밀번호 변경. access_token 쿠키를 Bearer 헤더로 바꿔 백엔드에 보내고, 성공(204)하면 두 쿠키를 지운다.
// 백엔드는 바꾸기 전에 로그인한 모든 기기의 재발급을 막으므로, 이 기기도 다시 로그인해야 한다.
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

export async function PATCH(request: NextRequest) {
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
    backendResponse = await fetch(`${BACKEND_URL}/api/auth/password`, {
      method: "PATCH",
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
