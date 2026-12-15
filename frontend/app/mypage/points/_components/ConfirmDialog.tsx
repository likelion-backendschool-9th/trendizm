"use client";

import { useEffect, useId, useRef, type ReactNode } from "react";
import styles from "@/app/mypage/points/page.module.css";

// 되돌릴 수 없는 일(환불)을 하기 전에 묻는 팝업. NoticeDialog와 같은 모양이고 버튼이 둘이다.
// 처리하는 동안(busy)에는 버튼을 끄고 Esc로도 닫히지 않게 한다.

type ConfirmDialogProps = {
  open: boolean;
  title: string;
  /** 제목 아래 내용 */
  children: ReactNode;
  confirmLabel: string;
  busy: boolean;
  onConfirm: () => void;
  onCancel: () => void;
};

export default function ConfirmDialog({ open, title, children, confirmLabel, busy, onConfirm, onCancel }: ConfirmDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open && !dialog.open) {
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      className={styles.dialog}
      // Esc는 처리 중이 아닐 때만 취소로 본다
      onCancel={(event) => {
        event.preventDefault();
        if (!busy) onCancel();
      }}
    >
      {open && (
        <div className={styles.dialogBox}>
          <h2 id={titleId} className={styles.dialogTitle}>
            {title}
          </h2>
          {children}
          <div className={styles.dialogActions}>
            <button type="button" className={styles.dialogSecondary} onClick={onCancel} disabled={busy}>
              취소
            </button>
            <button type="button" className={styles.dialogButton} onClick={onConfirm} disabled={busy} autoFocus>
              {busy ? "처리 중..." : confirmLabel}
            </button>
          </div>
        </div>
      )}
    </dialog>
  );
}
