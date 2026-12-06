"use client";

import { useEffect, useId, useRef, useState } from "react";
import {
  MAX_DETAIL_LENGTH,
  PERIODS,
  RELEASE_TYPES,
  SANCTION_REASONS,
  type AdminMember,
  type MemberSanctionHistory,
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

// 이용 제한·해제 팝업. 제한할 때는 사유·기간·위반 내용을, 풀 때는 푸는 이유를 받는다.
// 기간이 끝나면 저절로 풀리고, 이미 발급된 액세스 토큰은 만료(30분)까지 쓸 수 있다.
// 제한할 때는 열면서 그 회원의 제재 이력을 받아, 사유를 고르면 같은 사유의 최근 1년 횟수에 맞는 권장 기간을 미리 골라 둔다(#186).
// 관리자가 기간을 직접 고른 뒤에는 덮어쓰지 않는다. 권장 기간을 받지 못해도 제한은 할 수 있다.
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
  /** 권장 기간을 정하는 제재 이력. 받는 중이면 null, 받지 못했으면 "failed" */
  const [history, setHistory] = useState<MemberSanctionHistory | "failed" | null>(null);
  /** 관리자가 기간을 직접 골랐는지. 고른 뒤에는 사유를 바꿔도 권장 기간으로 덮어쓰지 않는다 */
  const [periodTouched, setPeriodTouched] = useState(false);
  // 이력이 오기 전에 사유를 먼저 골랐으면, 이력이 왔을 때 그 사유의 권장 기간을 채운다(응답 처리에서 최신 값을 읽으려고 ref에도 둔다)
  const reasonRef = useRef("");
  const periodTouchedRef = useRef(false);
  const detailId = useId();
  const suspending = member !== null && !member.suspended;
  const memberId = member?.id;

  // 팝업은 열 때마다 새로 만들어지므로(부르는 쪽 key) 열 때 한 번 받는다
  useEffect(() => {
    if (!suspending || memberId === undefined) return;
    let ignore = false;
    apiFetch<MemberSanctionHistory>(`/api/admin/members/${memberId}/sanctions`).then(
      (loaded) => {
        if (ignore) return;
        setHistory(loaded);
        const recommended = loaded.reasons.find((item) => item.reason === reasonRef.current)?.recommendedPeriod;
        if (recommended && !periodTouchedRef.current) setPeriod((current) => current || recommended);
      },
      () => {
        if (!ignore) setHistory("failed");
      },
    );
    return () => {
      ignore = true;
    };
  }, [suspending, memberId]);

  const reasonCount =
    history && history !== "failed" ? history.reasons.find((item) => item.reason === reason) : undefined;

  function chooseReason(slug: string) {
    setReason(slug);
    reasonRef.current = slug;
    const recommended =
      history && history !== "failed" ? history.reasons.find((item) => item.reason === slug)?.recommendedPeriod : undefined;
    if (recommended && !periodTouched) setPeriod(recommended);
  }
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
            {/* 사유에 따라 권장 기간이 정해지므로 사유를 먼저 고른다 */}
            <Choice
              label="제한 사유"
              placeholder="사유를 골라 주세요"
              options={SANCTION_REASONS}
              value={reason}
              onChange={chooseReason}
            />
            <Choice
              label="제한 기간"
              placeholder="기간을 골라 주세요"
              options={PERIODS}
              value={period}
              onChange={(slug) => {
                setPeriod(slug);
                setPeriodTouched(true);
                periodTouchedRef.current = true;
              }}
              hint={recommendationHint(history, reasonCount)}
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
  hint,
}: {
  label: string;
  placeholder: string;
  options: { slug: string; label: string }[];
  value: string;
  onChange: (slug: string) => void;
  /** 선택 목록 아래 안내 */
  hint?: string | null;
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
      {hint && <span className="field-hint">{hint}</span>}
    </label>
  );
}

/**
 * 기간 아래 안내. 사유를 고르기 전에는 최근 1년 전체 위반 수만, 고른 뒤에는 그 사유로 몇 번째인지와 권장 기간을 함께 보인다.
 * 권장 기간은 사유별이라, 여러 사유로 자주 위반한 회원은 전체 수를 보고 관리자가 기간을 올린다
 */
function recommendationHint(
  history: MemberSanctionHistory | "failed" | null,
  reasonCount: MemberSanctionHistory["reasons"][number] | undefined,
) {
  if (history === null) return "권장 기간을 불러오는 중...";
  if (history === "failed") return "권장 기간을 불러오지 못했어요. 기간을 직접 골라 주세요.";
  const total = `최근 1년 전체 위반 ${history.recentViolationCount}회`;
  if (!reasonCount) return total;
  const period = PERIODS.find((item) => item.slug === reasonCount.recommendedPeriod)?.label ?? reasonCount.recommendedPeriod;
  return `${reasonCount.reasonLabel} ${reasonCount.recentCount + 1}회째 · 권장 ${period} · ${total}`;
}
