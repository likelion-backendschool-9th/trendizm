// 로그인이 필요한 화면에 로그인 안 한 상태로 들어오면, 화면을 그리기 전에 로그인 화면으로 보낸다.
// 여기서는 쿠키가 있는지만 본다. 토큰이 진짜 유효한지는 백엔드가 API마다 확인한다(쿠키를 위조해 들어와도 빈 화면만 보인다).
//
// access_token 쿠키는 액세스 토큰 수명이 지나면 사라지고, refresh_token 쿠키는 /api/auth 경로에만 보내져서 여기서 안 보인다.
// 그래서 access_token이 없으면 바로 로그인으로 보내지 않고 /api/auth/session에서 재발급을 먼저 시도한다.
//   access_token 있음 → 그대로 통과
//   없음 → /api/auth/session?next=원래주소 → 재발급 성공: 원래 주소 / 실패: /login?next=원래주소
// Location은 경로만 보낸다. 배포에서 Next는 nginx 뒤라 request.nextUrl이 내부 주소(localhost)이기 때문이다.
import { NextResponse, type NextRequest } from "next/server";

const ACCESS_TOKEN_COOKIE = "access_token";

export function proxy(request: NextRequest) {
  if (request.cookies.has(ACCESS_TOKEN_COOKIE)) {
    return NextResponse.next();
  }
  const next = new URLSearchParams({ next: request.nextUrl.pathname + request.nextUrl.search });
  return new NextResponse(null, { status: 307, headers: { Location: `/api/auth/session?${next}` } });
}

export const config = {
  // 로그인이 필요한 화면. 새 화면을 만들면 여기에 추가한다
  matcher: ["/mypage/:path*", "/admin/:path*", "/item/new"],
};
