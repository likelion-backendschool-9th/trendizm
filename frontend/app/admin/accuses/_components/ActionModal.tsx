"use client";

import { useId, useState } from "react";
import styles from "@/app/admin/accuses/_components/Accuses.module.css";
import {
  actionInfo,
  needsReason,
  notifiesAuthor,
  runAction,
  topReason,
  type AccuseAction,
} from "@/app/admin/accuses/_lib/actions";
import { REASONS, type AccuseSummary } from "@/app/admin/accuses/_lib/types";
import Modal from "@/components/Modal";
import { ApiError } from "@/lib/api/types";

export type PendingAction = { action: AccuseAction; accuse: AccuseSummary };

type ActionModalProps = {
  /** 확인받을 처리. null이면 닫혀 있다 */
  pending: PendingAction | null;
  onClose: () => void;
  /** 처리에 성공하면 불린다(모달은 스스로 닫힌다) */
  onDone: (action: AccuseAction, accuse: AccuseSummary) => void;
};

// 처리 전 확인 팝업. 숨기거나 지울 때는 사유도 고른다(가장 많은 신고 사유를 미리 골라 둔다).
export default function ActionModal({ pending, onClose, onDone }: ActionModalProps) {
  const reasonId = useId();
  const [reason, setReason] = useState(() => (pending ? topReason(pending.accuse) : "etc"));
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const info = pending && actionInfo(pending.action, pending.accuse);

  async function submit() {
    if (!pending) return;
    setSubmitting(true);
    setError(null);
    try {
      await runAction(pending.action, pending.accuse, reason);
      onClose();
      onDone(pending.action, pending.accuse);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "처리하지 못했어요. 잠시 후 다시 시도해 주세요.");
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={pending !== null}
      onClose={onClose}
      // 닫으면 실패했을 때 오류를 볼 수 없고, 다른 처리와 요청이 겹칠 수 있다
      busy={submitting}
      title={info?.title ?? ""}
      actions={
        <>
          <button type="button" className="btn btn-secondary" disabled={submitting} onClick={onClose}>
            취소
          </button>
          <button
            type="button"
            className={info?.danger ? "btn btn-danger" : "btn btn-primary"}
            disabled={submitting}
            onClick={() => void submit()}
          >
            {submitting ? "처리 중..." : info?.confirm}
          </button>
        </>
      }
    >
      {pending && info && (
        <>
          <p>{info.description(pending.accuse)}</p>
          {needsReason(pending.action, pending.accuse) && (
            <div className={`field ${styles.reasonField}`}>
              <label htmlFor={reasonId} className="field-label">
                처리 사유
              </label>
              <select
                id={reasonId}
                className="select"
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              >
                {REASONS.map((option) => (
                  <option key={option.slug} value={option.slug}>
                    {option.label}
                  </option>
                ))}
              </select>
              {notifiesAuthor(pending.accuse) && (
                <p className="field-hint">작성자에게 가는 알림에 함께 보여요.</p>
              )}
            </div>
          )}
          {error && (
            <p role="alert" className="field-error">
              {error}
            </p>
          )}
        </>
      )}
    </Modal>
  );
}
