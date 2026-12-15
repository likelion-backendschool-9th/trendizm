import { useSyncExternalStore } from "react";
import { sameOriginUrl } from "@/lib/safeRedirect";

/**
 * 로그인·회원가입 화면이 주고받는 "?next="(끝나면 돌아갈 주소). 브라우저에서만 부른다.
 * 로그인 화면 → 회원가입 → 추가 정보 입력으로 이어지는 동안 next를 그대로 넘기고, 마지막에만 같은 사이트 주소인지 확인한다(sameOriginUrl).
 * useSearchParams 대신 주소창을 직접 읽는다. 훅을 쓰면 운영 빌드에서 Suspense가 필요하다(로그인 화면과 같은 방식).
 */

/** 지금 주소의 ?next= 값. 없으면 null */
export function currentNext(): string | null {
  return new URLSearchParams(window.location.search).get("next");
}

/** path에 지금 주소의 ?next=를 붙인다. 없으면 path 그대로. 예: "/signup" → "/signup?next=%2Fitem%2F1%23comments" */
export function withNext(path: string, next: string | null = currentNext()): string {
  return next ? `${path}?next=${encodeURIComponent(next)}` : path;
}

/** 끝나고 갈 주소. ?next=가 같은 사이트 주소면 그 주소(#자리 포함), 아니면 첫 화면 */
export function nextDestination(): string {
  return sameOriginUrl(currentNext(), window.location.origin);
}

/**
 * 화면에 그리는 링크용 withNext. 로그인 ↔ 회원가입 링크처럼 ?next=를 이어 넘길 때 쓴다.
 * 서버에서 그릴 때는 주소창을 모르므로 path 그대로 그리고, 브라우저에서 ?next=를 붙인다
 */
export function useWithNext(path: string): string {
  return useSyncExternalStore(
    () => () => {},
    () => withNext(path),
    () => path,
  );
}

/**
 * 화면에 그리는 링크용 nextDestination. 추가 정보 입력의 건너뛰기·첫 화면으로 링크처럼 끝나고 갈 곳으로 보낼 때 쓴다.
 * 서버에서 그릴 때는 주소창을 모르므로 첫 화면("/")으로 그리고, 브라우저에서 바꾼다
 */
export function useNextDestination(): string {
  return useSyncExternalStore(
    () => () => {},
    () => nextDestination(),
    () => "/",
  );
}
