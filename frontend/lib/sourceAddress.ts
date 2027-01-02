import { useSyncExternalStore } from "react";

/**
 * 밈 출처 주소를 보는 기기에 맞게 고른다. 서버가 PC 주소(sourceUrl)와 모바일 주소(sourceMobileUrl)를 함께 주고,
 * 화면은 어느 쪽을 보일지만 정한다(사이트별 규칙은 서버에만 있다). 두 주소가 같은 출처도 많다.
 * 모바일 여부는 User-Agent로 본다(화면 폭으로 보면 데스크톱에서 창을 좁혔을 때 모바일 주소가 보인다).
 * 안드로이드 태블릿도 모바일로 본다. iPadOS는 맥 User-Agent를 보내 데스크톱이 된다.
 */

const MOBILE_USER_AGENT = /Mobi|Android|iPhone|iPad|iPod/;

/**
 * 이 기기에서 보일 출처 주소. 모바일이면 mobileUrl, 아니면 desktopUrl.
 * 서버에서 그릴 때는 기기를 모르므로 PC 주소로 그리고, 모바일 브라우저에서 바꾼다(lib/nextParam.ts와 같은 방식)
 */
export function useSourceUrlForDevice(desktopUrl: string, mobileUrl: string): string {
  return useSyncExternalStore(
    () => () => {},
    () => (MOBILE_USER_AGENT.test(navigator.userAgent) ? mobileUrl : desktopUrl),
    () => desktopUrl,
  );
}
