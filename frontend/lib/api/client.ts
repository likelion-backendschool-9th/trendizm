"use client";

// 브라우저(클라이언트 컴포넌트)에서 백엔드 API를 부를 때 쓰는 함수.
// - 주소는 백엔드 경로 그대로 쓴다. 예: apiFetch<LoginMember>("/api/auth/login", { method: "POST", body: {...} })
//   Next 서버(app/api, BFF)가 받아서 쿠키의 토큰을 Authorization 헤더로 바꿔 백엔드에 전달한다.
// - 로그인 토큰은 HttpOnly 쿠키라서 자바스크립트로 다루지 않는다. 브라우저가 알아서 붙인다.
// - 401(로그인 만료)이면 /api/auth/reissue로 토큰을 한 번 새로 받고 원래 요청을 다시 보낸다.
//   재발급이 401이어도 다시 보낸다. 다른 탭이 먼저 재발급해 쿠키가 이미 바뀌었을 수 있기 때문이다.
//   그래도 401이면 로그인 화면으로 보낸다(redirectOnUnauthorized: false로 끌 수 있다).
//   재발급이 네트워크 오류나 5xx로 실패하면 로그인이 풀렸는지 알 수 없다. 이때는 401이 아니라
//   code "REISSUE_UNAVAILABLE"인 ApiError(status는 0 또는 5xx)를 던지고, 로그인 화면으로 보내지 않는다.
// - 실패하면 ApiError를 던진다. code, message, errors(필드별 오류)가 들어 있다.
//   서버에 닿지 못한 경우도 code "NETWORK_ERROR"인 ApiError라서 instanceof ApiError 하나로 처리한다.
//   (Next 서버에 못 닿으면 status 0, Next 서버가 백엔드에 못 닿으면 status 502)
// - 답변처럼 조금씩 오는 응답(SSE)을 POST로 받을 때는 apiStream을 쓴다(EventSource는 GET만 된다).

import { ApiError, fetchOrNetworkError, readErrorResponse } from "./types";

export type ApiFetchOptions = Omit<RequestInit, "body"> & {
  /**
   * 객체를 넘기면 JSON으로 보낸다. FormData와 파일(Blob·File)은 그대로 보낸다.
   * 파일을 보낼 때는 headers에 Content-Type을 직접 적는다. 예: CSV 업로드는 "text/csv"
   * (브라우저가 붙이는 파일 종류는 운영체제마다 다르다. 윈도우의 .csv는 application/vnd.ms-excel이다)
   */
  body?: unknown;
  /** 재발급 후에도 401이면 로그인 화면으로 이동할지. 기본 true */
  redirectOnUnauthorized?: boolean;
};

const LOGIN_PATH = "/login";

/** 같은 탭에서 동시에 여러 요청이 401을 받아도 재발급은 한 번만 한다. 재발급 응답의 상태 코드(네트워크 오류면 0)를 돌려준다 */
let reissuing: Promise<number> | null = null;

function reissueOnce(): Promise<number> {
  if (!reissuing) {
    reissuing = fetch("/api/auth/reissue", { method: "POST", credentials: "same-origin" })
      .then((response) => response.status)
      .catch(() => 0)
      .finally(() => {
        reissuing = null;
      });
  }
  return reissuing;
}

/**
 * /api/auth 아래지만 액세스 토큰이 필요한 경로. 401이면 다른 API처럼 재발급을 시도한다.
 * 내 정보(/me), 비밀번호 변경(/password), 회원 탈퇴(/withdraw)
 */
const TOKEN_REQUIRED_AUTH_PATHS = ["/api/auth/me", "/api/auth/password", "/api/auth/withdraw"];

/** 로그인·가입·재발급·로그아웃 요청은 401을 받아도 재발급을 시도하지 않는다 */
function isAuthRequest(path: string): boolean {
  return path.startsWith("/api/auth/") && !TOKEN_REQUIRED_AUTH_PATHS.includes(path);
}

function goToLogin() {
  if (typeof window === "undefined" || window.location.pathname === LOGIN_PATH) {
    return;
  }
  const next = window.location.pathname + window.location.search;
  // 컴포넌트 밖의 공통 함수라 useRouter를 쓸 수 없고, 로그인이 풀렸으니 화면 상태도 비우는 게 맞아 전체 이동을 한다
  // eslint-disable-next-line @next/next/no-location-assign-relative-destination
  window.location.assign(`${LOGIN_PATH}?next=${encodeURIComponent(next)}`);
}

/** 요청을 보내고 성공한 응답을 그대로 돌려준다. 401이면 재발급 후 한 번 더 보내고, 실패하면 ApiError를 던진다 */
async function request(path: string, options: ApiFetchOptions, accept: string): Promise<Response> {
  const { body, redirectOnUnauthorized = true, headers, ...init } = options;
  // JSON으로 바꾸지 않고 그대로 보내는 본문
  const isRawBody =
    (typeof FormData !== "undefined" && body instanceof FormData) ||
    (typeof Blob !== "undefined" && body instanceof Blob);

  const send = () =>
    fetchOrNetworkError(path, {
      ...init,
      credentials: "same-origin",
      headers: {
        Accept: accept,
        ...(body !== undefined && !isRawBody ? { "Content-Type": "application/json" } : {}),
        ...headers,
      },
      body: body === undefined ? undefined : isRawBody ? (body as FormData | Blob) : JSON.stringify(body),
    });

  let response = await send();

  if (response.status === 401 && !isAuthRequest(path)) {
    const reissueStatus = await reissueOnce();
    // 200: 새 토큰으로 다시 보낸다. 401: 다른 탭이 먼저 재발급했을 수 있으니 바뀐 쿠키로 한 번 더 보낸다
    if (reissueStatus === 200 || reissueStatus === 401) {
      response = await send();
    } else if (reissueStatus === 0 || reissueStatus >= 500) {
      // 백엔드나 Redis가 잠깐 멈춘 것일 수 있다. 401로 끝내면 로그인돼 있는 회원을 로그인 화면으로 보낸다
      throw new ApiError(reissueStatus, {
        code: "REISSUE_UNAVAILABLE",
        message: "로그인 상태를 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.",
      });
    }
  }

  if (!response.ok) {
    const error = new ApiError(response.status, await readErrorResponse(response));
    if (response.status === 401 && !isAuthRequest(path) && redirectOnUnauthorized) {
      goToLogin();
    }
    throw error;
  }
  return response;
}

export async function apiFetch<T = void>(path: string, options: ApiFetchOptions = {}): Promise<T> {
  const response = await request(path, options, "application/json");
  if (response.status === 204 || response.headers.get("Content-Length") === "0") {
    return undefined as T;
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/** SSE 응답을 받는다. 본문은 부른 쪽이 response.body로 읽는다. 시작하기 전의 실패는 apiFetch와 같은 ApiError다 */
export function apiStream(path: string, options: ApiFetchOptions = {}): Promise<Response> {
  return request(path, options, "text/event-stream, application/json");
}
