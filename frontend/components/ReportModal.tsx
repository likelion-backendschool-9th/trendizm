"use client";

import { useId, useState, type FormEvent } from "react";
import BModal from "@/components/BModal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 신고 모달. 의견·댓글·후기·질문처럼 다른 사람이 쓴 글의 "신고" 버튼이 연다.
// 쓰는 화면: /lookup/[slug], /lookup/[slug]/[id], /rating/[id]/like·dislike, /item/[id]
// 사유는 백엔드 AccuseReason(accuse/domain/enums)과 같다. 기타는 신고 내용이 필수이고, 내용은 500자까지다.
//
// 예:
// const [target, setTarget] = useState<ReportTarget | null>(null);
// <button type="button" onClick={() => setTarget({ label: `${nickname} 님의 댓글`, path: `/api/lookup/comments/${id}/accuses` })}>신고</button>
// <ReportModal target={target} onClose={() => setTarget(null)} onDone={() => showToast("신고를 접수했어요")} />

export type ReportTarget = {
  /** 누구의 무엇을 신고하는지. 예: "밈수집가 님의 의견" */
  label: string;
  /**
   * 신고를 보낼 API 주소. 예: /api/lookup/comments/3/accuses
   * 아직 신고 API와 연결하지 않은 대상은 비워 둔다. 그러면 보내지 않고 준비 중이라고 알린다.
   */
  path?: string;
};

const REASONS = [
  { slug: "sexual", label: "선정적" },
  { slug: "hate", label: "혐오·비하" },
  { slug: "ad", label: "광고" },
  { slug: "false_info", label: "허위 정보" },
  { slug: "etc", label: "기타" },
] as const;

type ReasonSlug = (typeof REASONS)[number]["slug"];

const DESCRIPTION_MAX = 500;

type ReportModalProps = {
  /** 신고할 대상. null이면 닫혀 있다 */
  target: ReportTarget | null;
  onClose: () => void;
  /** 신고가 접수된 뒤에 불린다(모달은 스스로 닫힌다) */
  onDone?: () => void;
  /**
   * 이미 신고한 대상(ACCUSE_ALREADY_EXISTS)이면 불린다(모달은 스스로 닫힌다). 화면이 버튼을 "신고함"으로 바꿀 때 쓴다.
   * 넘기지 않으면 서버 문구를 모달 안에 보인다
   */
  onAlreadyReported?: () => void;
};

export default function ReportModal({ target, onClose, onDone, onAlreadyReported }: ReportModalProps) {
  return (
    // 대상이 바뀌면 고른 사유와 내용을 비우도록 대상마다 새로 그린다
    <ReportForm
      key={target ? `${target.path ?? ""}|${target.label}` : "closed"}
      target={target}
      onClose={onClose}
      onDone={onDone}
      onAlreadyReported={onAlreadyReported}
    />
  );
}

function ReportForm({ target, onClose, onDone, onAlreadyReported }: ReportModalProps) {
  const descriptionId = useId();
  const errorId = useId();
  const [reason, setReason] = useState<ReasonSlug | null>(null);
  const [description, setDescription] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!target || pending) return;

    const written = description.trim();
    if (!reason) {
      setError("신고 사유를 골라 주세요.");
      return;
    }
    if (reason === "etc" && !written) {
      setError("기타 사유로 신고할 때는 신고 내용을 입력해 주세요.");
      return;
    }
    if (!target.path) {
      // 신고 API와 연결하지 않은 대상(path 없음)은 보내지 않는다. 연결할 때 그 화면에서 path를 넘긴다
      setError("이 글의 신고 접수는 아직 준비 중이에요.");
      return;
    }

    setPending(true);
    setError(null);
    try {
      await apiFetch(target.path, { method: "POST", body: { reason, description: written || null } });
      onClose();
      onDone?.();
    } catch (caught) {
      if (onAlreadyReported && caught instanceof ApiError && caught.code === "ACCUSE_ALREADY_EXISTS") {
        onClose();
        onAlreadyReported();
        return;
      }
      // 이미 신고한 대상, 내가 쓴 글 등은 서버가 보낸 문구를 그대로 보인다
      setError(caught instanceof ApiError ? caught.message : "신고를 접수하지 못했어요. 잠시 후 다시 시도해 주세요.");
    } finally {
      setPending(false);
    }
  }

  return (
    <BModal
      open={target !== null}
      onClose={onClose}
      title="신고하기"
      onSubmit={submit}
      actions={
        <>
          <button type="button" className="b-btn b-btn-sec" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="b-btn b-btn-pri" disabled={pending}>
            신고하기
          </button>
        </>
      }
    >
      <p className="b-sub b-fs-small">
        신고 사유를 골라 주세요. 같은 대상은 한 번만 신고할 수 있어요.
      </p>
      {target && (
        <div className="b-field">
          <span className="b-lab">신고 대상</span>
          <div className="b-ro">{target.label}</div>
        </div>
      )}
      <fieldset className="b-field">
        <legend className="sr-only">신고 사유</legend>
        {REASONS.map((item) => (
          <label key={item.slug} className="b-reason">
            <input
              type="radio"
              name="reason"
              value={item.slug}
              checked={reason === item.slug}
              onChange={() => {
                setReason(item.slug);
                setError(null);
              }}
            />
            {item.label}
          </label>
        ))}
      </fieldset>
      <div className="b-field">
        <label htmlFor={descriptionId} className="b-lab">
          신고 내용 <span className="b-mut b-fw-normal">(기타는 필수)</span>
        </label>
        <textarea
          id={descriptionId}
          className="b-textarea"
          maxLength={DESCRIPTION_MAX}
          placeholder={`어떤 점이 문제인지 알려 주세요 (${DESCRIPTION_MAX}자 이내)`}
          value={description}
          aria-describedby={error ? errorId : undefined}
          onChange={(event) => {
            setDescription(event.target.value);
            setError(null);
          }}
        />
      </div>
      {error && (
        <p id={errorId} role="alert" className="b-err">
          {error}
        </p>
      )}
    </BModal>
  );
}
