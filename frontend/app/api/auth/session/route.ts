// 로그인이 필요한 화면에 access_token 쿠키 없이 들어왔을 때 proxy.ts가 보내는 곳(화면 이동용 GET).
// /api/auth 경로라 refresh_token 쿠키가 같이 온다. 재발급에 성공하면 원래 화면으로, 실패하면 로그인 화면으로 보낸다.
// - 5xx나 네트워크 오류면 로그인이 풀렸는지 알 수 없다. 로그인 화면 대신 다시 확인하는 화면(/login-check)으로 보낸다(#346)
// - 403(이용 제한)이면 두 쿠키를 지운다. 401이면 지우지 않는다(이유는 reissue/route.ts 참고)
// - Location은 경로만 보낸다(이유는 proxy.ts 참고)
// - 다른 사이트가 이 주소로 링크를 걸어도 그 사람의 토큰이 새로 바뀔 뿐이라 GET으로 둔다
import { NextResponse, type NextRequest } from "next/server";
import { BACKEND_URL, clearAuthCookies, REFRESH_TOKEN_COOKIE, setAuthCookies, type LoginResponse } from "@/lib/api/bff";
import { sameOriginPath } from "@/lib/safeRedirect";

export async function GET(request: NextRequest) {
  const next = sameOriginPath(request.nextUrl.searchParams.get("next"), request.nextUrl.origin);
  const query = new URLSearchParams({ next });
  const login = `/login?${query}`;
  const loginCheck = `/login-check?${query}`;

  const refreshToken = request.cookies.get(REFRESH_TOKEN_COOKIE)?.value;
  if (!refreshToken) {
    return redirectTo(login);
  }

  let backendResponse: Response;
  try {
    backendResponse = await fetch(`${BACKEND_URL}/api/auth/reissue`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ refreshToken }),
      cache: "no-store",
    });
  } catch {
    return redirectTo(loginCheck);
  }

  if (backendResponse.status >= 500) {
    return redirectTo(loginCheck);
  }
  if (!backendResponse.ok) {
    const response = redirectTo(login);
    if (backendResponse.status === 403) {
      clearAuthCookies(response);
    }
    return response;
  }

  const response = redirectTo(next);
  setAuthCookies(response, (await backendResponse.json()) as LoginResponse);
  return response;
}

function redirectTo(path: string) {
  return new NextResponse(null, { status: 307, headers: { Location: path } });
}
