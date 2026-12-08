"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import BlockConfirm from "@/app/item/_components/BlockConfirm";
import { useBToast } from "@/components/BToast";

// 질문 글·추천 아이템의 "차단" 버튼. 확인 팝업(BlockConfirm)을 거쳐 차단하고 화면을 다시 그린다.
// 댓글은 목록을 직접 다시 받아야 해서 Comments가 BlockConfirm을 따로 쓴다.
// 차단하면 이 버튼이 있던 카드(추천 아이템)가 목록에서 빠질 수 있다. 그때 알림이 같이 사라지지 않게
// onBlocked를 주면 부르는 쪽이 알림을 띄운다. 주지 않으면 이 버튼이 띄운다.

type BlockButtonProps = {
  nickname: string;
  path: string;
  className?: string;
  /** 차단한 뒤 알림 문구를 넘긴다. 주면 이 버튼은 알림을 띄우지 않는다 */
  onBlocked?: (message: string) => void;
};

export default function BlockButton({
  nickname,
  path,
  className = "b-btn b-btn-ghost b-btn-sm",
  onBlocked,
}: BlockButtonProps) {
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
          const message = `${nickname} 님을 차단했어요`;
          if (onBlocked) {
            onBlocked(message);
          } else {
            showToast(message);
          }
          startRefresh(() => router.refresh());
        }}
      />
      {toast}
    </>
  );
}
