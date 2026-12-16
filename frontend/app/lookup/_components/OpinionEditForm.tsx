"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition, type FormEvent } from "react";
import styles from "@/app/lookup/_components/OpinionCard.module.css";
import type { MemeOpinion } from "@/app/lookup/_lib/types";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type OpinionEditFormProps = {
  opinion: MemeOpinion;
  /** 취소했거나, 저장한 내용이 화면에 나타날 때 부른다 */
  onClose: () => void;
};

// 내 의견 수정. 카드의 뜻과 설명 자리에 들어간다. 실패하면 쓴 글을 두고 이유를 보인다.
export default function OpinionEditForm({ opinion, onClose }: OpinionEditFormProps) {
  const router = useRouter();
  const [saving, setSaving] = useState(false);
  const [refreshing, startTransition] = useTransition();
  const [error, setError] = useState<ApiError | null>(null);
  const [examples, setExamples] = useState<string[]>(opinion.examples.length > 0 ? opinion.examples : [""]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setSaving(true);
    setError(null);
    try {
      await apiFetch(`/api/lookup/interpretations/${opinion.id}`, {
        method: "PATCH",
        body: {
          meaning: String(form.get("meaning") ?? "").trim(),
          content: String(form.get("content") ?? "").trim(),
          examples: examples.map((example) => example.trim()).filter((example) => example.length > 0),
        },
      });
      // 고친 내용을 받을 때까지 폼을 두어 옛 내용이 잠깐 보이지 않게 한다
      startTransition(() => {
        router.refresh();
        onClose();
      });
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught);
      }
    } finally {
      setSaving(false);
    }
  }

  const busy = saving || refreshing;
  return (
    <form onSubmit={submit} className={styles.editForm}>
      {error && error.errors.length === 0 && (
        <p role="alert" className="notice notice-danger">
          {error.message}
        </p>
      )}
      <label className="field">
        <span className="field-label">뜻</span>
        <input className="input" name="meaning" required maxLength={100} defaultValue={opinion.meaning} />
        {error?.fieldMessage("meaning") && <span className="field-error">{error.fieldMessage("meaning")}</span>}
      </label>
      <label className="field">
        <span className="field-label">설명</span>
        <textarea
          className={`textarea ${styles.editContent}`}
          name="content"
          required
          maxLength={5000}
          defaultValue={opinion.content}
        />
        {error?.fieldMessage("content") && <span className="field-error">{error.fieldMessage("content")}</span>}
      </label>
      <div className="field">
        <span className="field-label">예문 (선택)</span>
        <span className="field-hint">최대 3개, 각 50자</span>
        {examples.map((example, index) => (
          <div key={index} className={styles.exampleRow}>
            <input
              className="input"
              value={example}
              maxLength={50}
              placeholder="이 뜻이 쓰인 문장을 적어 주세요"
              aria-label={`예문 ${index + 1}`}
              aria-invalid={error?.fieldMessage("examples") ? true : undefined}
              onChange={(event) =>
                setExamples((current) => current.map((item, i) => (i === index ? event.target.value : item)))
              }
            />
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setExamples((current) => current.filter((_, i) => i !== index))}
            >
              삭제
            </button>
          </div>
        ))}
        {examples.length < 3 && (
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setExamples((current) => (current.length >= 3 ? current : [...current, ""]))}
          >
            예문 추가
          </button>
        )}
        {error?.fieldMessage("examples") && (
          <span role="alert" className="field-error">
            {error.fieldMessage("examples")}
          </span>
        )}
      </div>
      <div className={styles.editActions}>
        <button type="button" className="btn btn-secondary btn-sm" disabled={busy} onClick={onClose}>
          취소
        </button>
        <button type="submit" className="btn btn-primary btn-sm" disabled={busy}>
          {busy ? "저장 중..." : "저장"}
        </button>
      </div>
    </form>
  );
}
