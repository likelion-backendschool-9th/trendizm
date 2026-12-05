"use client";

import { useId, useState } from "react";
import { REASONS } from "@/app/admin/accuses/_lib/types";
import styles from "@/app/admin/items/_components/Items.module.css";
import type { AdminItemQuestion } from "@/app/admin/items/_lib/types";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type VisibilityModalProps = {
  /** 숨기거나 숨김을 풀 질문 글. null이면 닫혀 있다 */
  question: AdminItemQuestion | null;
  onClose: () => void;
  /** 처리에 성공하면 처리하기 전의 글로 불린다(모달은 스스로 닫힌다) */
  onDone: (question: AdminItemQuestion) => void;
};

// 숨김·숨김 해제 확인 팝업. 숨길 때는 글쓴이에게 알림이 가므로 사유를 직접 골라야 한다(밈 관리의 팝업과 같은 흐름).
export default function VisibilityModal({ question, onClose, onDone }: VisibilityModalProps) {
  const reasonId = useId();
  const [reason, setReason] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const hiding = question !== null && question.status !== "hidden";

  async function submit() {
    if (!question) return;
    setSubmitting(true);
    setError(null);
    try {
      await apiFetch(`/api/admin/moderation/item-questions/${question.id}/visibility`, {
        method: "PUT",
        body: hiding ? { hidden: true, reason } : { hidden: false },
      });
      onClose();
      onDone(question);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "처리하지 못했어요. 잠시 후 다시 시도해 주세요.");
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={question !== null}
      onClose={onClose}
      // 닫으면 실패했을 때 오류를 볼 수 없다
      busy={submitting}
      title={question ? `‘${question.title}’ 글${hiding ? "을 숨길까요?" : "의 숨김을 해제할까요?"}` : ""}
      actions={
        <>
          <button type="button" className="btn btn-secondary" disabled={submitting} onClick={onClose}>
            취소
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={submitting || (hiding && !reason)}
            onClick={() => void submit()}
          >
            {submitting ? "처리 중..." : hiding ? "숨기기" : "숨김 해제"}
          </button>
        </>
      }
    >
      <p>
        {hiding
          ? "사용자 화면에서 보이지 않게 돼요. 이 글에 대기 중인 신고가 있으면 함께 처리돼요."
          : "사용자 화면에 다시 보여요."}
      </p>
      {hiding && (
        <div className={`field ${styles.reason}`}>
          <label htmlFor={reasonId} className="field-label">
            처리 사유
          </label>
          <select id={reasonId} className="select" value={reason} onChange={(event) => setReason(event.target.value)}>
            <option value="" disabled>
              사유를 골라 주세요
            </option>
            {REASONS.map((option) => (
              <option key={option.slug} value={option.slug}>
                {option.label}
              </option>
            ))}
          </select>
          <p className="field-hint">글쓴이에게 가는 알림에 함께 보여요.</p>
        </div>
      )}
      {error && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
    </Modal>
  );
}
