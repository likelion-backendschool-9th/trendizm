"use client";

import { useState } from "react";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 질문 글의 "나도 궁금해요"(POST·DELETE /api/items/{id}/curious). 누르면 바로 수를 바꾸고, 실패하면 되돌린다.
// 내 글은 누를 수 없어서 수만 보인다. 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다.
// count·curious는 서버에서 그릴 때 받은 값이다. 재발급 뒤 다시 그려 값이 바뀌면, 이 화면에서 누르기 전까지는 그 값을 따른다.

type CuriousButtonProps = {
  questionId: number;
  count: number;
  curious: boolean;
  mine: boolean;
};

export default function CuriousButton({ questionId, count, curious, mine }: CuriousButtonProps) {
  /** 이 화면에서 누른 결과. 누르기 전에는 null이라 서버에서 받은 값을 보인다 */
  const [pressed, setPressed] = useState<{ count: number; curious: boolean } | null>(null);
  const [pending, setPending] = useState(false);
  const [toast, showToast] = useBToast();
  const current = pressed ?? { count, curious };

  async function toggle() {
    const next = { count: current.count + (current.curious ? -1 : 1), curious: !current.curious };
    setPressed(next);
    setPending(true);
    try {
      await apiFetch(`/api/items/${questionId}/curious`, { method: current.curious ? "DELETE" : "POST" });
    } catch (error) {
      setPressed(current);
      // 로그인하지 않았으면 apiFetch가 로그인 화면으로 보내는 중이라 안내를 띄우지 않는다
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      showToast("반영하지 못했어요. 잠시 후 다시 시도해 주세요");
    } finally {
      setPending(false);
    }
  }

  if (mine) {
    return (
      <span className="b-vote" title="내 질문에는 누를 수 없어요">
        <Icon name="thumb-up" size={16} />
        나도 궁금해요 <span className="num">{current.count}</span>
      </span>
    );
  }
  return (
    <>
      <button type="button" className="b-vote" aria-pressed={current.curious} disabled={pending} onClick={toggle}>
        <Icon name="thumb-up" size={16} />
        나도 궁금해요 <span className="num">{current.count}</span>
      </button>
      {toast}
    </>
  );
}
