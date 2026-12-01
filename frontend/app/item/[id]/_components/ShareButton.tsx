"use client";

import { useBToast } from "@/components/BToast";

type ShareButtonProps = {
  title: string;
};

// 공유. 휴대폰처럼 공유 창(navigator.share)이 있으면 그걸 열고, 없으면 지금 주소를 클립보드에 복사한다.
// 복사 결과는 짧은 알림(토스트)으로 알린다.
export default function ShareButton({ title }: ShareButtonProps) {
  const [toast, showToast] = useBToast();

  async function share() {
    const url = window.location.href;
    try {
      if (navigator.share) {
        await navigator.share({ title, url });
        return;
      }
      await navigator.clipboard.writeText(url);
      showToast("링크를 복사했어요");
    } catch (error) {
      // 공유 창을 닫은 경우(AbortError)는 알리지 않는다
      if (error instanceof DOMException && error.name === "AbortError") {
        return;
      }
      showToast("복사하지 못했어요. 주소창의 링크를 복사해 주세요");
    }
  }

  return (
    <>
      <button type="button" onClick={share} className="b-btn b-btn-ghost b-btn-sm">
        공유
      </button>
      {toast}
    </>
  );
}
