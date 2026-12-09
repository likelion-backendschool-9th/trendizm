"use client";

import { useCallback, useEffect, useState, type ReactNode } from "react";

// 짧은 알림(토스트). 검정 바탕 흰 글자로 화면 아래 가운데에 1.8초 떴다 사라진다.
// 모양과 움직임은 styles/components-b.css의 .b-toast가 정한다.
//
// 예:
// const [toast, showToast] = useBToast();
// ...
// <button onClick={() => showToast("링크를 복사했어요")}>공유</button>
// {toast}

/** 알림이 떠 있는 시간(ms). .b-toast의 animation 길이와 같아야 한다 */
const TOAST_MS = 1800;

export function useBToast(): [ReactNode, (message: string) => void] {
  // 같은 문구를 연달아 띄워도 다시 나타나게 번호를 같이 둔다
  const [toast, setToast] = useState<{ id: number; message: string } | null>(null);

  useEffect(() => {
    if (!toast) return;
    const timer = window.setTimeout(() => setToast(null), TOAST_MS);
    return () => window.clearTimeout(timer);
  }, [toast]);

  const show = useCallback((message: string) => {
    setToast((prev) => ({ id: (prev?.id ?? 0) + 1, message }));
  }, []);

  const node = toast ? (
    <div key={toast.id} role="status" className="b-toast">
      {toast.message}
    </div>
  ) : null;

  return [node, show];
}
