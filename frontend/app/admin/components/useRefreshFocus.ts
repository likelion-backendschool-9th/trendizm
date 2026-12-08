"use client";

import { useEffect, useRef } from "react";

/**
 * 처리에 성공한 뒤 목록을 다시 받는 동안 버튼이 꺼져 초점이 body로 빠진다.
 * refreshing이 끝나면 초점을 옮긴다.
 * - 그 항목이 목록에 남아 있고 버튼(또는 선택)이 켜져 있으면 action
 * - 목록에서 빠졌으면 title
 * - 목록이 비었으면 empty
 * refreshing은 옮길 요소가 화면에 있을 때까지 true로 둔다.
 * 마우스로 처리해도 스크롤이 움직이지 않게 preventScroll을 쓴다.
 * ref는 부르는 쪽이 만들어 넘긴다. 이 훅은 다 받은 뒤에만 읽는다.
 */
export function useRefreshFocus(
  refreshing: boolean,
  items: { id: number }[],
  action: { readonly current: HTMLElement | null },
  title: { readonly current: HTMLHeadingElement | null },
  empty: { readonly current: HTMLElement | null },
) {
  const pendingId = useRef<number | null>(null);
  // 처리 직후 렌더에서는 아직 버튼을 끄기 전이다. 그때 옮기면 이어지는 갱신에서 다시 빠진다.
  const sawRefresh = useRef(false);
  const scrollY = useRef(0);

  useEffect(() => {
    if (pendingId.current === null) return;
    if (refreshing) {
      sawRefresh.current = true;
      return;
    }
    if (!sawRefresh.current) return;
    sawRefresh.current = false;
    const id = pendingId.current;
    pendingId.current = null;
    const still = items.some((item) => item.id === id);
    const node = action.current;
    const enabled = node !== null && !("disabled" in node && node.disabled);
    const target = still && enabled ? node : items.length === 0 ? empty.current : title.current;
    target?.focus({ preventScroll: true });
    // 팝업이 닫히며 브라우저가 스크롤을 옮긴 뒤에도, 처리 전 위치로 되돌린다
    if (window.scrollY !== scrollY.current) window.scrollTo(0, scrollY.current);
  }, [refreshing, items, action, title, empty]);

  return (id: number) => {
    pendingId.current = id;
    sawRefresh.current = false;
    scrollY.current = window.scrollY;
  };
}
