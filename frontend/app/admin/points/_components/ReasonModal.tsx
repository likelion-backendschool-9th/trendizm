"use client";

import { useId, useRef, useState } from "react";
import styles from "@/app/admin/points/page.module.css";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

const MAX_REASON_LENGTH = 200;

type ReasonModalProps = {
  /** 환불인지 결제 취소인지. null이면 닫혀 있다 */
  mode: "refund" | "void" | null;
  chargeId: number | null;
  onClose: () => void;
  /** 처리에 성공하면 불린다. 모달은 스스로 닫는다 */
  onDone: () => void;
  /** 처리에 실패하면 불린다. 모달은 오류를 보이며 열어 둔다 */
  onFailed: () => void;
};

// 환불·결제 취소 사유. 비었거나 200자를 넘기면 보내지 않는다. 처리 중에는 한 번만 보낸다.
export default function ReasonModal({ mode, chargeId, onClose, onDone, onFailed }: ReasonModalProps) {
  const [reason, setReason] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const sending = useRef(false);
  const reasonId = useId();
  const title = mode === "void" ? "결제 취소" : "환불";
  const ready = reason.trim().length > 0 && reason.length <= MAX_REASON_LENGTH;

  async function submit() {
    if (mode === null || chargeId === null || !ready || sending.current) {
      return;
    }
    sending.current = true;
    setSubmitting(true);
    setError(null);
    try {
      await apiFetch(`/api/admin/points/charges/${chargeId}/refund`, {
        method: "POST",
        body: { reason: reason.trim() },
      });
      onDone();
      onClose();
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.");
      onFailed();
    } finally {
      sending.current = false;
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={mode !== null}
      busy={submitting}
      onClose={onClose}
      title={title}
      actions={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose} disabled={submitting}>
            취소
          </button>
          <button type="button" className="btn btn-primary" onClick={submit} disabled={submitting || !ready}>
            {submitting ? "처리 중..." : title}
          </button>
        </>
      }
    >
      <div className={styles.form}>
        <div className="field">
          <label htmlFor={reasonId} className="field-label">
            사유 (필수)
          </label>
          <textarea
            id={reasonId}
            className="textarea"
            rows={3}
            maxLength={MAX_REASON_LENGTH}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          <p className="field-hint">{reason.length}/{MAX_REASON_LENGTH}자. 비우면 처리하지 않습니다.</p>
        </div>
      </div>
      {error && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
    </Modal>
  );
}
