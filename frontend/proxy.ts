// 로그인이 필요한 화면에 로그인 안 한 상태로 들어오면, 화면을 그리기 전에 로그인 화면으로 보낸다.
// 여기서는 쿠키가 있는지만 본다. 토큰이 진짜 유효한지는 백엔드가 API마다 확인한다(쿠키를 위조해 들어와도 빈 화면만 보인다).
//
// access_token 쿠키는 액세스 토큰 수명이 지나면 사라지고, refresh_token 쿠키는 /api/auth 경로에만 보내져서 여기서 안 보인다.
// 그래서 access_token이 없으면 바로 로그인으로 보내지 않고 /api/auth/session에서 재발급을 먼저 시도한다.
//   access_token 있음 → 그대로 통과
//   없음 → /api/auth/session?next=원래주소 → 재발급 성공: 원래 주소 / 실패: /login?next=원래주소
//
// 배포에서 Next는 nginx 뒤라 request.nextUrl이 내부 주소(localhost)다. proxy는 경로만 있는 Location을 허용하지 않아
// 절대 주소가 필요하므로, 주소의 출처는 nginx가 넘겨 주는 X-Forwarded-Host·X-Forwarded-Proto(없으면 Host)로 만든다
// (bff.ts isCrossSiteWrite와 같은 기준).
import { NextResponse, type NextRequest } from "next/server";

const ACCESS_TOKEN_COOKIE = "access_token";

export function proxy(request: NextRequest) {
  if (request.cookies.has(ACCESS_TOKEN_COOKIE)) {
    return NextResponse.next();
  }
  const url = publicUrl(request);
  url.pathname = "/api/auth/session";
  url.search = new URLSearchParams({ next: request.nextUrl.pathname + request.nextUrl.search }).toString();
  return NextResponse.redirect(url);
}

/** 브라우저가 보고 있는 우리 사이트 주소. 헤더가 없거나 이상하면 Next가 아는 주소를 쓴다 */
function publicUrl(request: NextRequest): URL {
  const url = request.nextUrl.clone();
  const host = request.headers.get("x-forwarded-host") ?? request.headers.get("host");
  const proto = request.headers.get("x-forwarded-proto");
  try {
    const origin = new URL(`${proto === "https" || proto === "http" ? proto : url.protocol.replace(":", "")}://${host}`);
    url.protocol = origin.protocol;
    url.hostname = origin.hostname;
    url.port = origin.port; // 포트 없는 host면 내부 포트(3000)가 남지 않게 비운다
  } catch {
    // host가 없거나 주소로 읽을 수 없으면 그대로 둔다
  }
  return url;
}

/**
 * 링크 미리 불러오기(prefetch) 요청은 proxy를 거치지 않는다(아래 missing). 거치면 화면에 링크가 보이기만 해도
 * /api/auth/session이 리프레시 토큰을 쓰고(재발급), 같은 순간 화면의 apiFetch 재발급과 겹칠 수 있다.
 * prefetch 헤더는 proxy 안에서는 지워져서 보이지 않으므로 matcher의 missing으로 거른다(Next proxy 문서).
 * 대신 로그인 전 화면에서 보호 화면으로 가는 링크는 prefetch={false}로 둬서, 누를 때 이 proxy를 거치게 한다.
 * config는 빌드할 때 그대로 읽히므로 상수로 빼지 않고 값을 직접 적는다.
 */
export const config = {
  // 로그인이 필요한 화면. 새 화면을 만들면 여기에 추가하고, 로그인 전 화면에서 거기로 가는 링크는 prefetch={false}로 둔다
  matcher: [
    {
      source: "/chat",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
    {
      source: "/mypage/:path*",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
    {
      source: "/admin/:path*",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
    {
      source: "/item/new",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
    {
      source: "/lookup/:word/new",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
  ],
};
