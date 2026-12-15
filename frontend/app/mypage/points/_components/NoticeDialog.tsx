"use client";

import { useEffect, useId, useRef } from "react";
import styles from "@/app/mypage/points/page.module.css";

// 충전·환불 결과를 알리는 팝업. 확인을 누르거나 Esc를 누르면 닫힌다.
// 이 화면은 --c-* 묶음이라 components/Modal.tsx·BModal.tsx 대신 브라우저의 <dialog>를 직접 쓴다.
// 열린 동안 초점이 팝업 안에 머물고 Esc로 닫히는 것은 브라우저가 해 준다.

/** title이 없으면 tone에 맞는 충전 제목을 쓴다 */
export type Notice = { tone: "success" | "info" | "danger"; text: string; title?: string };

const TITLES: Record<Notice["tone"], string> = {
  success: "충전 완료",
  info: "결제 확인 중",
  danger: "충전 실패",
};

export default function NoticeDialog({ notice, onClose }: { notice: Notice | null; onClose: () => void }) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (notice && !dialog.open) {
      dialog.showModal();
    } else if (!notice && dialog.open) {
      dialog.close();
    }
  }, [notice]);

  return (
    // Esc로 닫혀도 close 이벤트가 오므로 여기서 상태를 지운다
    <dialog ref={dialogRef} aria-labelledby={titleId} className={styles.dialog} onClose={onClose}>
      {notice && (
        <div className={styles.dialogBox} data-tone={notice.tone}>
          <h2 id={titleId} className={styles.dialogTitle}>
            {notice.title ?? TITLES[notice.tone]}
          </h2>
          <p className={styles.dialogText}>{notice.text}</p>
          <button type="button" className={styles.dialogButton} onClick={onClose} autoFocus>
            확인
          </button>
        </div>
      )}
    </dialog>
  );
}
