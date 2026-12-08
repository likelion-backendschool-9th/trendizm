"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import BlockConfirm from "@/app/item/_components/BlockConfirm";
import { useBToast } from "@/components/BToast";

// 질문 글·추천 아이템의 "차단" 버튼. 확인 팝업(BlockConfirm)을 거쳐 차단하고 화면을 다시 그린다.
// 댓글은 목록을 직접 다시 받아야 해서 Comments가 BlockConfirm을 따로 쓴다.

type BlockButtonProps = {
  nickname: string;
  path: string;
  className?: string;
};

export default function BlockButton({ nickname, path, className = "b-btn b-btn-ghost b-btn-sm" }: BlockButtonProps) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [refreshing, startRefresh] = useTransition();
  const [toast, showToast] = useBToast();

  return (
    <>
      <button type="button" className={className} onClick={() => setOpen(true)} disabled={refreshing}>
        차단
      </button>
      <BlockConfirm
        target={open ? { nickname, path } : null}
        onClose={() => setOpen(false)}
        onDone={() => {
          showToast(`${nickname} 님을 차단했어요`);
          startRefresh(() => router.refresh());
        }}
      />
      {toast}
    </>
  );
}
