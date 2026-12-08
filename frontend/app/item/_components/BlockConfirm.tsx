"use client";

import { useState } from "react";
import BModal from "@/components/BModal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 트렌드 아이템의 "작성자 차단" 확인 팝업. 질문 글·댓글·추천 아이템이 같이 쓴다.
// path는 그 글의 차단 주소다. 예: /api/items/42/block-author, /api/items/comments/7/block-author
// 차단하면 그 회원의 질문 글·추천은 아이템 화면에서 빠지고 댓글은 가려진다. 상대방에게는 알리지 않는다.
// 풀려면 마이페이지 > 차단한 회원(/mypage/blocks)에서 푼다.

export type BlockTarget = { nickname: string; path: string };

type BlockConfirmProps = {
  /** 차단할 작성자. null이면 닫혀 있다 */
  target: BlockTarget | null;
  onClose: () => void;
  /** 차단한 뒤 부른다. 화면을 다시 그리는 일은 부르는 쪽이 한다 */
  onDone: () => void;
};

export default function BlockConfirm({ target, onClose, onDone }: BlockConfirmProps) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function close() {
    setError(null);
    onClose();
  }

  async function block() {
    if (!target) return;
    setPending(true);
    setError(null);
    try {
      await apiFetch(target.path, { method: "POST" });
      onClose();
      onDone();
    } catch (caught) {
      // 로그인하지 않았으면 apiFetch가 로그인 화면으로 보내는 중이라 안내를 띄우지 않는다
      if (caught instanceof ApiError && caught.status === 401) {
        return;
      }
      setError(caught instanceof ApiError ? caught.message : "차단하지 못했어요. 잠시 후 다시 시도해 주세요.");
    } finally {
      setPending(false);
    }
  }

  return (
    <BModal
      open={target !== null}
      onClose={close}
      title={target ? `${target.nickname} 님을 차단할까요?` : "차단"}
      actions={
        <>
          <button type="button" className="b-btn b-btn-sec" onClick={close}>
            취소
          </button>
          <button type="button" className="b-btn b-btn-pri" onClick={block} disabled={pending}>
            {pending ? "차단 중..." : "차단하기"}
          </button>
        </>
      }
    >
      <p className="b-sub">
        이 회원의 질문 글과 추천 아이템이 트렌드 아이템에서 보이지 않고, 댓글은 가려져요. 상대방에게는 알리지 않아요.
      </p>
      <p className="b-sub b-fs-small">마이페이지 &gt; 차단한 회원에서 언제든 풀 수 있어요.</p>
      {error && (
        <p role="alert" className="b-note b-note-err">
          {error}
        </p>
      )}
    </BModal>
  );
}
