"use client";

import { useEffect, useId, useRef, type ReactNode } from "react";
import Icon from "@/components/Icon";

// 와이어프레임: 공통 · 모달 팝업 (modal)
// 제목 → 핵심 설명 → 보조 행동 / 주 행동 순서로 놓는다. 기본 너비 430px.
// 브라우저의 <dialog>를 쓴다. 열린 동안 초점이 모달 안에 머물고 Esc로 닫히는 것은 브라우저가 해 준다.
// 배경(모달 바깥)을 눌러 닫는 것만 직접 처리한다.
//
// 예:
// <Modal open={open} onClose={() => setOpen(false)} title="변경사항을 저장할까요?"
//   actions={<>
//     <button type="button" className="btn btn-secondary" onClick={() => setOpen(false)}>취소</button>
//     <button type="button" className="btn btn-primary" onClick={save}>저장하기</button>
//   </>}>
//   저장하면 현재 설정이 바로 반영됩니다.
// </Modal>

type ModalProps = {
  open: boolean;
  /** 닫기 버튼, Esc, 배경 클릭 때 불린다 */
  onClose: () => void;
  title: string;
  /** 핵심 설명 */
  children?: ReactNode;
  /** 아래쪽 버튼들. 보조 행동을 먼저, 주 행동을 마지막에 둔다 */
  actions?: ReactNode;
};

export default function Modal({ open, onClose, title, children, actions }: ModalProps) {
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
      className="modal"
      aria-labelledby={titleId}
      // Esc로 닫히면 브라우저가 close 이벤트를 보낸다. 부모의 open 상태를 맞춘다
      onClose={onClose}
      // dialog 자신을 눌렀다면 내용 바깥(배경)을 누른 것이다
      onClick={(event) => {
        if (event.target === event.currentTarget) {
          onClose();
        }
      }}
    >
      <div className="modal-head">
        <h2 id={titleId} className="modal-title">
          {title}
        </h2>
        <button type="button" className="btn btn-ghost btn-icon btn-sm" aria-label="닫기" onClick={onClose}>
          <Icon name="close" size={18} />
        </button>
      </div>
      {children && <div className="modal-body">{children}</div>}
      <div className="modal-foot">{actions}</div>
    </dialog>
  );
}
