// 로그인한 회원 정보(헤더 표시용). 백엔드 GET /api/auth/me에 access_token 쿠키를 Bearer 헤더로 붙여 전달한다.
// - 액세스 토큰 쿠키가 없으면 백엔드를 부르지 않고 바로 401을 준다. 백엔드도 토큰 없이는 401이라 부르면 왕복만 낭비다.
//   리프레시 토큰 쿠키가 있으면(액세스 토큰만 만료) apiFetch가 이 401을 보고 재발급한 뒤 다시 부른다.
// - 쿠키가 하나도 없는데 로그인 여부만 알고 싶은 요청(OPTIONAL_AUTH_HEADER, lib/api/loginCheck.ts)에는 401 대신 200 null을 준다(#267).
//   비로그인 방문자의 브라우저에 401과 재발급 요청이 쌓이지 않게 하기 위해서다.
// - 여기서는 재발급하지 않는다. 401이면 apiFetch가 /api/auth/reissue로 재발급하고 다시 부른다(탭 동시 재발급도 거기서 처리한다).
import { NextResponse, type NextRequest } from "next/server";
import { ACCESS_TOKEN_COOKIE, BACKEND_URL, backendUnavailable, REFRESH_TOKEN_COOKIE } from "@/lib/api/bff";
import { OPTIONAL_AUTH_HEADER } from "@/lib/api/optionalAuth";

export async function GET(request: NextRequest) {
  const accessToken = request.cookies.get(ACCESS_TOKEN_COOKIE)?.value;
  if (!accessToken) {
    if (!request.cookies.has(REFRESH_TOKEN_COOKIE) && request.headers.get(OPTIONAL_AUTH_HEADER) === "1") {
      return NextResponse.json(null, { headers: { "Cache-Control": "no-store" } });
    }
    return NextResponse.json(
      { code: "UNAUTHORIZED", message: "로그인이 필요합니다." },
      { status: 401, headers: { "Cache-Control": "no-store" } },
    );
  }

  let backendResponse: Response;
  try {
    backendResponse = await fetch(`${BACKEND_URL}/api/auth/me`, {
      headers: { Accept: "application/json", Authorization: `Bearer ${accessToken}` },
      cache: "no-store",
    });
  } catch {
    return backendUnavailable();
  }
  return new NextResponse(backendResponse.body, {
    status: backendResponse.status,
    headers: {
      "Content-Type": backendResponse.headers.get("Content-Type") ?? "application/json",
      "Cache-Control": "no-store",
    },
  });
}
