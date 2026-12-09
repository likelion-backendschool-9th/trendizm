"use client";

import { useEffect, useId, useRef, type FormEventHandler, type ReactNode } from "react";

// b- 클래스를 쓰는 화면(메인, 호·불호 평점, 트렌드 아이템, 로그인·회원가입)과 신고 모달의 팝업.
// 그 밖의 화면은 components/Modal.tsx를 쓴다.
// 모양: 최대 430px(wide는 520px), 둥근 모서리 14px, 버튼은 오른쪽 아래 [취소][확인]. styles/components-b.css의 .b-layer, .b-modal.
// 브라우저의 <dialog>를 쓴다. 열린 동안 초점이 팝업 안에 머물고 Esc로 닫히는 것은 브라우저가 해 준다.
// <dialog>가 화면 전체를 덮는 어두운 배경이고, 그 안의 상자가 팝업이다. 배경을 누르면 닫힌다.
//
// 예:
// <BModal open={open} onClose={close} title="추천 이유를 볼까요?"
//   actions={<>
//     <button type="button" className="b-btn b-btn-sec" onClick={close}>취소</button>
//     <button type="button" className="b-btn b-btn-pri" onClick={unlock}>100P 사용하기</button>
//   </>}>
//   <p className="b-sub">100P를 쓰면 추천 이유와 판매처를 볼 수 있어요.</p>
// </BModal>

type BModalProps = {
  open: boolean;
  /** 닫기 버튼, Esc, 배경 클릭 때 불린다 */
  onClose: () => void;
  title: string;
  children?: ReactNode;
  /** 아래쪽 버튼들. 보조 행동을 먼저, 주 행동을 마지막에 둔다 */
  actions?: ReactNode;
  /** 입력칸이 많은 팝업은 520px로 넓힌다 */
  wide?: boolean;
  /** 넘기면 상자를 <form>으로 그린다. actions의 주 버튼을 type="submit"으로 둔다 */
  onSubmit?: FormEventHandler<HTMLFormElement>;
};

export default function BModal({ open, onClose, title, children, actions, wide = false, onSubmit }: BModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open && !dialog.open) {
      dialog.showModal();
      // 브라우저는 첫 번째 누를 수 있는 것(닫기 버튼)에 초점을 둔다. 입력칸이 있으면 첫 입력칸으로 옮긴다
      dialog.querySelector<HTMLElement>("input, textarea, select")?.focus();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  const boxClass = wide ? "b-modal b-modal-wide" : "b-modal";
  const content = (
    <>
      <div className="b-modal-h">
        <h2 id={titleId}>{title}</h2>
        <button type="button" className="b-ib b-ib-sm" aria-label="닫기" onClick={onClose}>
          ✕
        </button>
      </div>
      {children}
      {actions && <div className="b-m-act">{actions}</div>}
    </>
  );

  return (
    <dialog
      ref={dialogRef}
      className="b-layer"
      aria-labelledby={titleId}
      // Esc로 닫히면 브라우저가 close 이벤트를 보낸다. 부모의 open 상태를 맞춘다
      onClose={onClose}
      // dialog 자신을 눌렀다면 상자 바깥(배경)을 누른 것이다
      onClick={(event) => {
        if (event.target === event.currentTarget) {
          onClose();
        }
      }}
    >
      {onSubmit ? (
        <form className={boxClass} onSubmit={onSubmit} noValidate>
          {content}
        </form>
      ) : (
        <div className={boxClass}>{content}</div>
      )}
    </dialog>
  );
}
