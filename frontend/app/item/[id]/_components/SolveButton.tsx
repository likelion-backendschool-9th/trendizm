"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 질문한 사람만 보는 "해결됨으로 표시" / "해결 취소" 버튼(POST·DELETE /api/items/{id}/solved).
// 바꾼 뒤에는 화면을 다시 그려(router.refresh) 상태 태그도 함께 바뀌게 한다.
// 새 화면이 올 때까지(useTransition) 버튼을 막아 둬서, 글자·태그가 바뀌기 전에 다시 눌리지 않게 한다.

type SolveButtonProps = {
  questionId: number;
  solved: boolean;
};

export default function SolveButton({ questionId, solved }: SolveButtonProps) {
  const router = useRouter();
  const [pending, setPending] = useState(false);
  const [refreshing, startRefresh] = useTransition();
  const [toast, showToast] = useBToast();

  async function toggle() {
    setPending(true);
    try {
      await apiFetch(`/api/items/${questionId}/solved`, { method: solved ? "DELETE" : "POST" });
      showToast(solved ? "해결 표시를 풀었어요" : "해결됨으로 표시했어요");
      startRefresh(() => router.refresh());
    } catch (error) {
      // 로그인하지 않았으면 apiFetch가 로그인 화면으로 보내는 중이라 안내를 띄우지 않는다
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      showToast("바꾸지 못했어요. 잠시 후 다시 시도해 주세요");
    } finally {
      setPending(false);
    }
  }

  return (
    <>
      <button type="button" className="b-btn b-btn-ghost b-btn-sm" disabled={pending || refreshing} onClick={toggle}>
        <Icon name={solved ? "refresh" : "check"} size={16} />
        {solved ? "해결 취소" : "해결됨으로 표시"}
      </button>
      {toast}
    </>
  );
}
