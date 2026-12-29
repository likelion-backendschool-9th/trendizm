import { useSyncExternalStore } from "react";

/**
 * 밈 출처 주소를 보는 기기에 맞게 보인다(#341).
 * 디시인사이드 글은 모바일 주소(https://m.dcinside.com/board|mini/ID/N)로 저장된다(백엔드 SourceUrl.normalize).
 * 모바일 주소만 보고는 일반·마이너 갤러리를 알 수 없어, 데스크톱에서는 일반 갤러리 주소로 보이고 디시가 마이너 갤러리로 옮겨 준다.
 * 미니 갤러리는 id가 따로라 mini 주소로 바꾼다.
 * 모바일 여부는 디시와 같이 User-Agent로 본다(화면 폭으로 보면 데스크톱에서 창을 좁혔을 때 모바일 주소가 보인다).
 * 안드로이드 태블릿도 디시가 모바일 글을 주므로 모바일로 본다. iPadOS는 맥 User-Agent를 보내 데스크톱이 된다(디시도 같다).
 */

const DCINSIDE_MOBILE_POST = /^https:\/\/m\.dcinside\.com\/(board|mini)\/([A-Za-z0-9_]+)\/(\d+)$/;

const MOBILE_USER_AGENT = /Mobi|Android|iPhone|iPad|iPod/;

/** 데스크톱에서 보일 주소. 디시 모바일 글 주소면 데스크톱 글 주소로, 아니면 그대로 */
export function desktopSourceUrl(sourceUrl: string): string {
  const matched = DCINSIDE_MOBILE_POST.exec(sourceUrl);
  if (!matched) {
    return sourceUrl;
  }
  const [, kind, id, no] = matched;
  const board = kind === "mini" ? "mini/board" : "board";
  return `https://gall.dcinside.com/${board}/view/?id=${id}&no=${no}`;
}

/**
 * 이 기기에서 보일 출처 주소. 모바일이면 저장된 주소 그대로, 아니면 desktopSourceUrl.
 * 서버에서 그릴 때는 기기를 모르므로 데스크톱 주소로 그리고, 모바일 브라우저에서 바꾼다(lib/nextParam.ts와 같은 방식)
 */
export function useSourceUrlForDevice(sourceUrl: string): string {
  return useSyncExternalStore(
    () => () => {},
    () => (MOBILE_USER_AGENT.test(navigator.userAgent) ? sourceUrl : desktopSourceUrl(sourceUrl)),
    () => desktopSourceUrl(sourceUrl),
  );
}
