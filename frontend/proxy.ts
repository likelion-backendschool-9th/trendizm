// 로그인이 필요한 화면에 로그인 안 한 상태로 들어오면, 화면을 그리기 전에 로그인 화면으로 보낸다.
// /admin 밖에서는 쿠키가 있는지만 본다. 토큰이 진짜 유효한지는 백엔드가 API마다 확인한다(쿠키를 위조해 들어와도 빈 화면만 보인다).
//
// access_token 쿠키는 액세스 토큰 수명이 지나면 사라지고, refresh_token 쿠키는 /api/auth 경로에만 보내져서 여기서 안 보인다.
// 그래서 access_token이 없으면 바로 로그인으로 보내지 않고 /api/auth/session에서 재발급을 먼저 시도한다.
//   access_token 있음 → 그대로 통과(/admin은 아래 관리자 확인을 거친다)
//   없음 → /api/auth/session?next=원래주소 → 재발급 성공: 원래 주소 / 실패: /login?next=원래주소
//          (5xx·네트워크 오류라 로그인이 풀렸는지 모르면 /login-check?next=원래주소)
//
// 배포에서 Next는 nginx 뒤라 request.nextUrl이 내부 주소(localhost)다. proxy는 경로만 있는 Location을 허용하지 않아
// 절대 주소가 필요하므로, 주소의 출처는 nginx가 넘겨 주는 X-Forwarded-Host·X-Forwarded-Proto(없으면 Host)로 만든다
// (bff.ts isCrossSiteWrite와 같은 기준).
//
// 주소만 보고 없는 화면임을 알 수 있으면(숫자가 아닌 글 번호, 없는 카테고리) 화면을 그리기 전에 404로 바꾼다(#274, knownMissing).
// 화면 안의 notFound()는 Suspense 안이라 이미 200으로 보내기 시작한 뒤에 불려 상태가 200으로 남기 때문이다(noindex는 붙는다).
// 숫자 글 번호가 실제로 있는지는 여기서 묻지 않는다. 화면마다 백엔드 요청이 하나 더 늘고, 상세 조회는 조회수를 올린다.
//
// /admin은 로그인에 더해 관리자인지도 본다(adminOnly). 관리자가 아니면 없는 주소처럼 404를 보인다.
// 데이터는 백엔드가 API마다 막지만, 화면 틀과 아직 API를 연결하지 않은 화면은 그대로 보이기 때문이다.
import { NextResponse, type NextRequest } from "next/server";
import * as itemCategories from "@/app/item/_lib/categories";
import * as ratingCategories from "@/app/rating/_lib/categories";
import { BACKEND_URL } from "@/lib/api/bff";
import type { LoginMember } from "@/lib/api/types";

const ACCESS_TOKEN_COOKIE = "access_token";
/** 관리자인지 확인하는 요청을 기다리는 최대 시간 */
const ROLE_CHECK_TIMEOUT_MS = 5_000;
/** 사람마다 다른 /admin 응답에 붙인다. 공유 캐시와 브라우저 캐시 모두에 남기지 않는다 */
const PRIVATE = { "Cache-Control": "private, no-store" };

export async function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;
  if (knownMissing(pathname)) {
    return rewriteToNotFound(request);
  }
  if (!isLoginRequired(pathname)) {
    return NextResponse.next();
  }
  const accessToken = request.cookies.get(ACCESS_TOKEN_COOKIE)?.value;
  if (accessToken) {
    return isAdminPath(request.nextUrl.pathname) ? adminOnly(request, accessToken) : NextResponse.next();
  }
  if (isAdminPath(request.nextUrl.pathname) && !isDocumentNavigation(request)) {
    return adminSessionMissing();
  }
  return toSession(request);
}

/**
 * 주소창 이동·새로고침 같은 문서 요청인지. Next 화면 안 이동과 링크 미리 불러오기(prefetch)는 fetch라서 Sec-Fetch-Mode가
 * navigate가 아니다(cors). 브라우저 prefetch(Purpose·Sec-Purpose: prefetch)도 문서 요청이 아닌 것으로 본다.
 * Sec-Fetch-Mode를 보내지 않는 오래된 브라우저는 문서 요청으로 보고 지금처럼 재발급으로 보낸다.
 * (Next가 붙이는 Next-Router-Prefetch·RSC 헤더는 proxy 안에서 지워져 보이지 않아 이 헤더들로 판단한다)
 */
function isDocumentNavigation(request: NextRequest) {
  const purpose = request.headers.get("sec-purpose") ?? request.headers.get("purpose");
  if (purpose?.includes("prefetch")) {
    return false;
  }
  const mode = request.headers.get("sec-fetch-mode");
  return mode === null || mode === "navigate";
}

/**
 * /admin에 액세스 쿠키 없이 들어온 화면 안 이동·prefetch. 여기서 재발급하지 않는다.
 * 리프레시 토큰은 한 번 쓰면 바뀌어서, 화면에 보이는 링크마다 prefetch가 동시에 재발급하면 하나만 성공하고 나머지는
 * /login으로 가는데, Next가 그 결과를 "이 링크는 /login으로 간다"로 캐시한다(#162 리뷰).
 * RSC가 아닌 응답을 받으면 Next는 prefetch를 버리고, 링크를 누르면 전체 페이지 이동으로 바꾼다. 그 문서 요청이
 * 위의 재발급을 한 번만 탄다.
 */
function adminSessionMissing() {
  return new NextResponse(null, { status: 401, headers: PRIVATE });
}

/** 재발급을 시도하고 원래 주소로 돌아온다. 실패하면 /api/auth/session이 로그인 화면이나 다시 확인하는 화면(/login-check)으로 보낸다 */
function toSession(request: NextRequest) {
  const url = publicUrl(request);
  url.pathname = "/api/auth/session";
  url.search = new URLSearchParams({ next: request.nextUrl.pathname + request.nextUrl.search }).toString();
  return NextResponse.redirect(url);
}

/** 로그인이 필요한 화면. 아래 config의 로그인 화면 목록과 같게 둔다 */
function isLoginRequired(pathname: string) {
  return pathname === "/chat"
    || pathname === "/mypage" || pathname.startsWith("/mypage/")
    || isAdminPath(pathname)
    || pathname === "/item/new"
    || /^\/lookup\/[^/]+\/new$/.test(pathname);
}

const NUMBER = /^\d+$/;

/**
 * 주소만 보고 없는 화면임을 알 수 있는지. 화면의 notFound() 조건과 같은 것만 본다.
 * - /item/{id}, /rating/{id}/like|dislike, /lookup/{단어}/{id}: id가 숫자가 아니면 없음
 * - /item/cate/{대분류}[/{소분류}], /rating/cate/{대분류}[/{소분류}]: 카테고리 목록(_lib/categories.ts)에 없으면 없음
 * 그 밖의 주소(숫자 id의 글이 없을 때, 순위 카테고리처럼 백엔드에서 받는 목록)는 화면이 그리면서 판단한다.
 */
function knownMissing(pathname: string) {
  const parts = pathname.split("/").filter(Boolean).map((part) => {
    try {
      return decodeURIComponent(part);
    } catch {
      return part;
    }
  });
  const [section, second, third, fourth] = parts;
  if (section === "item") {
    if (second === "cate") {
      return parts.length >= 3 && parts.length <= 4 && !knownCategory(itemCategories, third, fourth);
    }
    return parts.length === 2 && second !== "new" && !NUMBER.test(second);
  }
  if (section === "rating") {
    if (second === "cate") {
      return parts.length >= 3 && parts.length <= 4 && !knownCategory(ratingCategories, third, fourth);
    }
    return parts.length === 3 && (third === "like" || third === "dislike") && !NUMBER.test(second);
  }
  if (section === "lookup") {
    return parts.length === 3 && third !== "new" && !NUMBER.test(third);
  }
  return false;
}

type CategoryLookup<C> = {
  findCategory: (slug: string) => C | undefined;
  findSubcategory: (category: C, slug: string) => unknown;
};

function knownCategory<C>(lookup: CategoryLookup<C>, categorySlug: string, subcategorySlug: string | undefined) {
  const category = lookup.findCategory(categorySlug);
  if (!category) {
    return false;
  }
  return subcategorySlug === undefined || lookup.findSubcategory(category, subcategorySlug) !== undefined;
}

/** 없는 경로(/404)로 바꿔 그려 app/not-found.tsx가 404 상태로 나오게 한다. 브라우저 주소는 그대로다 */
function rewriteToNotFound(request: NextRequest) {
  const url = request.nextUrl.clone();
  url.pathname = "/404";
  url.search = "";
  return NextResponse.rewrite(url);
}

function isAdminPath(pathname: string) {
  return pathname === "/admin" || pathname.startsWith("/admin/");
}

/**
 * 백엔드(GET /api/auth/me)에 물어 관리자면 통과, 아니면 404 화면을 그린다(주소는 그대로).
 * - 401(쿠키는 있는데 토큰이 무효)이면 쿠키가 없을 때와 같이 재발급으로 보낸다(화면 안 이동·prefetch면 adminSessionMissing). 통과시키면 아무 값이나 넣은 쿠키로
 *   관리자 화면 틀을 볼 수 있다. 쿠키는 토큰 수명과 함께 사라지므로 보통의 만료는 이미 쿠키 없음으로 이 흐름을 탄다.
 * - 403(이용 제한된 회원, MEMBER_SUSPENDED)은 관리자가 아닌 것으로 보고 404를 보인다. 관리자는 이용 제한을 걸 수 없다.
 * - 백엔드에 닿지 못하거나 그 밖의 응답이면 관리자인지 알 수 없으므로 막는다(503).
 * - 같은 /admin 주소가 사람마다 다른 응답(관리자 200, 그 밖 404)이므로 통과·404 모두 공유 캐시에 남지 않게 한다(PRIVATE).
 *   붙이지 않으면 Next가 미리 그린 화면에 붙이는 s-maxage가 그대로 나가, 중간 캐시가 한 사람의 응답을 모두에게 줄 수 있다.
 *   화면 안 링크의 prefetch 캐시는 x-nextjs-stale-time으로 정해져 영향이 없다.
 * - 본문을 쓰지 않는 응답도 본문을 닫는다(body.cancel). 읽지 않은 본문이 남으면 연결을 바로 다시 쓰지 못할 수 있다.
 * - /admin은 다른 화면과 달리 링크 미리 불러오기(prefetch)도 이 확인을 거친다(config). prefetch 헤더만 붙여 확인을
 *   건너뛰지 못하게 하기 위해서다. 그만큼 관리자 화면 안 링크의 prefetch마다 /api/auth/me를 한 번씩 더 부른다.
 *   관리자만 쓰는 화면이라 이 정도는 감수한다. 액세스 쿠키가 사라진 뒤의 prefetch는 재발급하지 않는다(adminSessionMissing).
 */
async function adminOnly(request: NextRequest, accessToken: string) {
  let response: Response;
  try {
    response = await fetch(`${BACKEND_URL}/api/auth/me`, {
      headers: { Accept: "application/json", Authorization: `Bearer ${accessToken}` },
      cache: "no-store",
      signal: AbortSignal.timeout(ROLE_CHECK_TIMEOUT_MS),
    });
  } catch {
    return roleCheckUnavailable();
  }
  if (!response.ok) {
    await response.body?.cancel().catch(() => {});
    if (response.status === 401) {
      return isDocumentNavigation(request) ? toSession(request) : adminSessionMissing();
    }
    return response.status === 403 ? notFound(request) : roleCheckUnavailable();
  }
  const member = (await response.json().catch(() => null)) as LoginMember | null;
  if (member?.role === "ADMIN") {
    return NextResponse.next({ headers: PRIVATE });
  }
  return notFound(request);
}

/** 없는 경로로 바꿔 그리면 app/not-found.tsx가 404 상태로 나온다. 브라우저 주소는 /admin 그대로다 */
function notFound(request: NextRequest) {
  const url = request.nextUrl.clone();
  url.pathname = "/404";
  url.search = "";
  return NextResponse.rewrite(url, { headers: PRIVATE });
}

function roleCheckUnavailable() {
  return new NextResponse("잠시 후 다시 시도해 주세요.", {
    status: 503,
    headers: { "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-store" },
  });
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
 * 단 /admin은 prefetch도 거친다(adminOnly 설명). 관리자인지 확인을 건너뛰지 못하게 하기 위해서다.
 * config는 빌드할 때 그대로 읽히므로 상수로 빼지 않고 값을 직접 적는다.
 */
export const config = {
  // 로그인이 필요한 화면. 새 화면을 만들면 여기와 isLoginRequired에 추가하고, 로그인 전 화면에서 거기로 가는 링크는 prefetch={false}로 둔다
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
    // /admin은 prefetch도 거친다(위 adminOnly 설명). 빼면 prefetch 헤더만 붙여 관리자 확인을 건너뛸 수 있다
    "/admin/:path*",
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
    // 주소만 보고 없는 화면을 404로 바꾸는 곳(knownMissing). 로그인은 보지 않는다
    {
      source: "/item/:path+",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
    {
      source: "/rating/:path+",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
    {
      source: "/lookup/:word/:id",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
  ],
};
