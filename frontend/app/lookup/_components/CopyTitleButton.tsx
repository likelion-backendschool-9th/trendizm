"use client";

import { useBToast } from "@/components/BToast";

type CopyTitleButtonProps = {
  title: string;
};

// 컨텐츠 제목을 클립보드에 복사한다. 복사 결과는 짧은 알림(토스트)으로 알린다.
export default function CopyTitleButton({ title }: CopyTitleButtonProps) {
  const [toast, showToast] = useBToast();

  async function copy() {
    try {
      await navigator.clipboard.writeText(title);
      showToast("제목을 복사했어요");
    } catch {
      showToast("복사하지 못했어요. 제목을 직접 선택해 복사해 주세요");
    }
  }

  return (
    <>
      <button type="button" onClick={copy} className="btn btn-ghost btn-sm">
        제목 복사
      </button>
      {toast}
    </>
  );
}
