"use client";

import { useState, type ReactNode } from "react";
import { useBToast } from "@/components/BToast";
import ReportModal, { type ReportTarget } from "@/components/ReportModal";

// 글·댓글 옆의 "신고" 버튼. 누르면 신고 모달을 열고, 접수되면 짧은 알림을 띄운다.
// 서버 컴포넌트 안에서도 쓸 수 있게 버튼과 모달 상태를 한데 묶었다.
// 버튼 모양은 그 화면에 맞춰 className으로 넘긴다(.btn을 쓰는 화면은 "action", b- 클래스를 쓰는 화면은 "b-btn b-btn-ghost b-btn-sm").
//
// 이미 신고한 대상이면(reported, 또는 이 화면에서 접수됐거나 서버가 "이미 신고함"이라고 하면) 누를 수 없는 "신고함" 버튼으로 바뀐다.
//
// 예: <ReportButton className="action" reported={comment.accusedByMe} target={{ label: `${author} 님의 댓글`, path: `/api/lookup/comments/${id}/accuses` }} />

type ReportButtonProps = {
  target: ReportTarget;
  className?: string;
  /** 버튼 안에 보일 내용. 기본은 "신고" */
  children?: ReactNode;
  /** 보는 사람이 이미 신고했는지(서버 응답의 accusedByMe) */
  reported?: boolean;
};

export default function ReportButton({ target, className, children = "신고", reported = false }: ReportButtonProps) {
  const [open, setOpen] = useState(false);
  /** 이 화면에서 접수했거나 서버가 이미 신고했다고 알려 준 경우 */
  const [reportedHere, setReportedHere] = useState(false);
  const [toast, showToast] = useBToast();

  return (
    <>
      {reported || reportedHere ? (
        <button type="button" className={className} disabled>
          신고함
        </button>
      ) : (
        <button type="button" className={className} onClick={() => setOpen(true)}>
          {children}
        </button>
      )}
      <ReportModal
        target={open ? target : null}
        onClose={() => setOpen(false)}
        onDone={() => {
          setReportedHere(true);
          showToast("신고를 접수했어요");
        }}
        onAlreadyReported={() => {
          setReportedHere(true);
          showToast("이미 신고한 글이에요");
        }}
      />
      {toast}
    </>
  );
}
