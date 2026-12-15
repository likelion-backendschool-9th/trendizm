"use client";

import { useEffect, useRef } from "react";

/**
 * 처리에 성공한 뒤 목록을 다시 받는 동안 버튼이 꺼져 초점이 body로 빠진다.
 * refreshing이 끝나면 초점을 옮긴다.
 * - 상세에 보이는 항목이 처리한 그 항목이고 버튼(또는 선택)이 켜져 있으면 action
 * - 다른 항목이 보이면(처리한 항목이 빠졌거나, 새 항목이 첫 줄에 들어와 상세가 바뀜) title
 * - 목록이 비었으면 empty
 * 기다리는 동안 사용자가 초점을 다른 곳(검색창, 다른 줄의 "보기" 등)으로 옮겼으면 초점과 스크롤을 건드리지 않는다.
 * refreshing은 옮길 요소가 화면에 있을 때까지 true로 둔다.
 * 마우스로 처리해도 스크롤이 움직이지 않게 preventScroll을 쓴다.
 * ref는 부르는 쪽이 만들어 넘긴다. 이 훅은 다 받은 뒤에만 읽는다.
 */
export function useRefreshFocus(
  refreshing: boolean,
  /** 상세에 보이는 항목 id. 목록이 비었으면 undefined */
  shownId: number | undefined,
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
    const node = action.current;
    const active = document.activeElement;
    // 초점이 빠졌거나(body, 꺼진 버튼) 상세 버튼에 남아 있을 때만 옮긴다.
    // 상세 버튼에 남은 경우도 옮기는 이유: 다시 받은 뒤 같은 버튼 자리에 다른 항목이 그려졌을 수 있다
    const lost =
      active === null || active === document.body || ("disabled" in active && active.disabled === true);
    if (!lost && active !== node) return;
    const enabled = node !== null && !("disabled" in node && node.disabled);
    const target = shownId === undefined ? empty.current : shownId === id && enabled ? node : title.current;
    target?.focus({ preventScroll: true });
    // 팝업이 닫히며 브라우저가 스크롤을 옮긴 뒤에도, 처리 전 위치로 되돌린다
    if (window.scrollY !== scrollY.current) window.scrollTo(0, scrollY.current);
  }, [refreshing, shownId, action, title, empty]);

  return (id: number) => {
    pendingId.current = id;
    // 이미 다시 받는 중이면 이번 처리도 그 기다림이 끝날 때 함께 끝낸다(그 사이 effect가 다시 돌지 않는다)
    sawRefresh.current = refreshing;
    scrollY.current = window.scrollY;
  };
}
