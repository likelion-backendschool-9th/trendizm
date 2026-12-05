"use client";

import { useId, useState } from "react";
import {
  MAX_DETAIL_LENGTH,
  PERIODS,
  RELEASE_TYPES,
  SANCTION_REASONS,
  type AdminMember,
} from "@/app/admin/members/_lib/types";
import styles from "@/app/admin/members/page.module.css";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type SanctionModalProps = {
  /** 이용을 제한하거나 풀 회원. null이면 닫혀 있다 */
  member: AdminMember | null;
  onClose: () => void;
  /** 처리에 성공하면 처리하기 전의 회원으로 불린다(모달은 스스로 닫힌다) */
  onDone: (member: AdminMember) => void;
  /** 그사이 회원의 상태가 바뀌어 처리하지 못했을 때(다른 관리자가 먼저 처리했거나 기간이 끝남). 오류를 보이도록 모달은 열어 둔다 */
  onStale: () => void;
};

// 이용 제한·해제 팝업. 제한할 때는 기간·사유·위반 내용을, 풀 때는 푸는 이유를 받는다.
// 기간이 끝나면 저절로 풀리고, 이미 발급된 액세스 토큰은 만료(30분)까지 쓸 수 있다.
export default function SanctionModal({ member, onClose, onDone, onStale }: SanctionModalProps) {
  const [period, setPeriod] = useState("");
  const [reason, setReason] = useState("");
  const [detail, setDetail] = useState("");
  const [releaseType, setReleaseType] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // 그사이 회원의 상태가 바뀌어 처리하지 못했으면, 이 팝업의 회원 정보는 옛것이라 다시 보내도 같은 오류가 난다.
  // 버튼을 끄고 닫은 뒤 새로 받은 상태를 보고 다시 열게 한다. 팝업은 열 때마다 새로 만들어져 처음 값으로 돌아간다
  const [stale, setStale] = useState(false);
  const detailId = useId();
  const suspending = member !== null && !member.suspended;
  const detailRequired = reason === "etc";
  const ready = suspending ? period && reason && (!detailRequired || detail.trim()) : releaseType;

  async function submit() {
    if (!member) return;
    setSubmitting(true);
    setError(null);
    const path = `/api/admin/members/${member.id}/sanctions`;
    try {
      if (suspending) {
        await apiFetch(path, { method: "POST", body: { period, reason, detail } });
      } else {
        await apiFetch(`${path}/${member.sanctionId}/release`, { method: "POST", body: { type: releaseType } });
      }
      onClose();
      onDone(member);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "처리하지 못했어요. 잠시 후 다시 시도해 주세요.");
      setSubmitting(false);
      if (caught instanceof ApiError && (caught.status === 404 || caught.status === 409)) {
        setStale(true);
        onStale();
      }
    }
  }

  return (
    <Modal
      open={member !== null}
      onClose={onClose}
      // 닫으면 실패했을 때 오류를 볼 수 없다
      busy={submitting}
      title={member ? `‘${member.nickname}’ 회원의 이용${suspending ? "을 제한할까요?" : " 제한을 해제할까요?"}` : ""}
      actions={
        <>
          <button type="button" className="btn btn-secondary" disabled={submitting} onClick={onClose}>
            취소
          </button>
          <button
            type="button"
            className={suspending ? "btn btn-danger" : "btn btn-primary"}
            disabled={submitting || stale || !ready}
            onClick={() => void submit()}
          >
            {submitting ? "처리 중..." : suspending ? "이용 제한" : "제한 해제"}
          </button>
        </>
      }
    >
      <p>
        {suspending
          ? "기간이 끝날 때까지 새로 로그인할 수 없어요. 이미 로그인한 기기는 최대 30분까지 더 쓸 수 있어요."
          : "바로 다시 로그인할 수 있어요."}
      </p>
      <div className={styles.form}>
        {suspending ? (
          <>
            <Choice
              label="제한 기간"
              placeholder="기간을 골라 주세요"
              options={PERIODS}
              value={period}
              onChange={setPeriod}
            />
            <Choice
              label="제한 사유"
              placeholder="사유를 골라 주세요"
              options={SANCTION_REASONS}
              value={reason}
              onChange={setReason}
            />
            <div className="field">
              <label htmlFor={detailId} className="field-label">
                위반 내용 {detailRequired ? "(필수)" : "(선택)"}
              </label>
              <textarea
                id={detailId}
                className="textarea"
                rows={3}
                maxLength={MAX_DETAIL_LENGTH}
                value={detail}
                onChange={(event) => setDetail(event.target.value)}
              />
              <p className="field-hint">
                사유와 위반 내용은 제한된 회원이 로그인할 때 보여요. 신고한 사람의 정보나 내부 메모는 적지 마세요.
              </p>
            </div>
          </>
        ) : (
          <Choice
            label="푸는 이유"
            placeholder="이유를 골라 주세요"
            options={RELEASE_TYPES}
            value={releaseType}
            onChange={setReleaseType}
          />
        )}
      </div>
      {error && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
    </Modal>
  );
}

// 처음에는 아무것도 고르지 않은 선택 목록. 실수로 기본값을 저장하지 않게 직접 고르게 한다.
function Choice({
  label,
  placeholder,
  options,
  value,
  onChange,
}: {
  label: string;
  placeholder: string;
  options: { slug: string; label: string }[];
  value: string;
  onChange: (slug: string) => void;
}) {
  return (
    <label className="field">
      <span className="field-label">{label}</span>
      <select className="select" value={value} onChange={(event) => onChange(event.target.value)}>
        <option value="" disabled>
          {placeholder}
        </option>
        {options.map((option) => (
          <option key={option.slug} value={option.slug}>
            {option.label}
          </option>
        ))}
      </select>
    </label>
  );
}
