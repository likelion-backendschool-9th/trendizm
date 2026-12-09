"use client";

import { useId, useState } from "react";
import styles from "@/app/admin/components/VisibilityModal.module.css";
import { REASONS } from "@/app/admin/accuses/_lib/types";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

/** 팝업 문구에 쓰는 대상 정보 */
export type VisibilityTarget = {
  id: number;
  hidden: boolean;
  /** 제목에 따옴표로 넣는 이름. 예: 질문 글 제목, 밈 단어 */
  name: string;
};

/**
 * 숨김 API(PUT {api}/{id}/visibility)와 숨길 때 알림을 받는 사람(owner)을 묶는다.
 * - 회원이 쓴 대상(밈 문서, 질문 글): owner가 꼭 있어야 하고, 숨길 때 알림에 들어갈 사유를 골라야 한다.
 *   백엔드도 사유가 없으면 400으로 거절하므로, 빠뜨리면 빌드(타입 검사)에서 막는다. 예: "글쓴이", "문서를 만든 회원"
 * - 관리자가 등록한 평점 콘텐츠, 수집된 피드: 알릴 사람이 없어 owner 없이 사유 칸 없이 숨긴다
 * 새 숨김 API를 쓰려면 여기에 경로를 추가한다
 */
type VisibilityApi =
  | {
      api:
        | "/api/admin/moderation/memes"
        | "/api/admin/moderation/item-questions"
        | "/api/admin/moderation/meme-interpretations";
      owner: string;
    }
  | { api: "/api/admin/ratings/contents" | "/api/admin/feeds"; owner?: never };

type VisibilityModalProps<T> = VisibilityApi & {
  /** 숨기거나 숨김을 풀 대상. null이면 닫혀 있다 */
  target: T | null;
  /** 대상을 부르는 말. 예: "글", "문서", "콘텐츠" */
  noun: string;
  /** 숨길 때 보이는 설명. 주지 않으면 대기 중인 신고가 함께 처리된다는 기본 문구 */
  hideHint?: string;
  describe: (target: T) => VisibilityTarget;
  onClose: () => void;
  /** 처리에 성공하면 처리하기 전의 대상으로 불린다(팝업은 스스로 닫힌다) */
  onDone: (target: T) => void;
};

// 관리자 숨김·숨김 해제 확인 팝업(밈 등록 관리, 트렌드 아이템 관리, 호불호 평점 관리).
// 대상을 쓴 회원이 있으면 숨길 때 그 회원에게 알림이 가므로 사유를 직접 골라야 한다.
// 닫을 때(취소·Esc·처리 성공)는 늘 close()를 거쳐 사유·오류·처리 중 상태를 비운다. 그래야 같은 팝업을 다시 열 때 버튼이 꺼진 채 남지 않는다.
// 팝업을 key로 새로 만들어 지우면 <dialog>가 close() 없이 사라져 키보드 초점이 누른 버튼으로 돌아오지 않는다(#246 리뷰).
export default function VisibilityModal<T>({
  target,
  api,
  noun,
  owner,
  hideHint,
  describe,
  onClose,
  onDone,
}: VisibilityModalProps<T>) {
  const reasonId = useId();
  const [reason, setReason] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const info = target === null ? null : describe(target);
  const hiding = info !== null && !info.hidden;
  const needsReason = hiding && owner !== undefined;

  function close() {
    setReason("");
    setError(null);
    setSubmitting(false);
    onClose();
  }

  async function submit() {
    if (target === null || info === null) return;
    setSubmitting(true);
    setError(null);
    try {
      await apiFetch(`${api}/${info.id}/visibility`, {
        method: "PUT",
        body: !hiding ? { hidden: false } : needsReason ? { hidden: true, reason } : { hidden: true },
      });
      close();
      onDone(target);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "처리하지 못했어요. 잠시 후 다시 시도해 주세요.");
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={info !== null}
      onClose={close}
      // 닫으면 실패했을 때 오류를 볼 수 없다
      busy={submitting}
      title={
        info
          ? `‘${info.name}’ ${noun}${hiding ? `${objectParticle(noun)} 숨길까요?` : "의 숨김을 해제할까요?"}`
          : ""
      }
      actions={
        <>
          <button type="button" className="btn btn-secondary" disabled={submitting} onClick={close}>
            취소
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={submitting || (needsReason && !reason)}
            onClick={() => void submit()}
          >
            {submitting ? "처리 중..." : hiding ? "숨기기" : "숨김 해제"}
          </button>
        </>
      }
    >
      <p>
        {hiding
          ? (hideHint ?? `사용자 화면에서 보이지 않게 돼요. 이 ${noun}에 대기 중인 신고가 있으면 함께 처리돼요.`)
          : "사용자 화면에 다시 보여요."}
      </p>
      {needsReason && (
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
          <p className="field-hint">{owner}에게 가는 알림에 함께 보여요.</p>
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

/** 받침이 있으면 "을", 없으면 "를". 예: 글을, 문서를 */
function objectParticle(word: string): string {
  const code = word.charCodeAt(word.length - 1) - 0xac00;
  return code >= 0 && code <= 11171 && code % 28 !== 0 ? "을" : "를";
}
