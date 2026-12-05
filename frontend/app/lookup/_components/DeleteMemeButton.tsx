"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import { useBToast } from "@/components/BToast";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { lookupHref } from "@/lib/lookupLinks";

type DeleteMemeButtonProps = {
  memeId: number;
  word: string;
  className?: string;
};

// 내가 만든 문서의 "문서 삭제". 다른 사람의 의견이나 반응이 있으면 서버가 막고, 그 이유를 짧은 알림으로 보인다.
export default function DeleteMemeButton({ memeId, word, className }: DeleteMemeButtonProps) {
  const router = useRouter();
  const [deleting, setDeleting] = useState(false);
  /** 지운 뒤 화면이 넘어가는 중. 이때 다시 누르면 이미 지운 문서라 404 알림이 뜬다 */
  const [leaving, startLeaving] = useTransition();
  const busy = deleting || leaving;
  const [toast, showToast] = useBToast();

  async function remove() {
    if (busy || !window.confirm("문서를 삭제할까요? 내가 쓴 의견도 함께 삭제되고 되돌릴 수 없어요.")) return;
    setDeleting(true);
    try {
      await apiFetch(`/api/lookup/memes/${memeId}`, { method: "DELETE" });
      startLeaving(() => {
        router.replace(lookupHref(word));
        router.refresh();
      });
    } catch (error) {
      if (error instanceof ApiError && error.status !== 401) {
        showToast(error.message);
      }
    } finally {
      setDeleting(false);
    }
  }

  return (
    <>
      <button type="button" className={className} aria-disabled={busy || undefined} onClick={remove}>
        문서 삭제
      </button>
      {toast}
    </>
  );
}
