"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition, type FormEvent } from "react";
import ExampleFields, { examplesToSend } from "@/app/lookup/_components/ExampleFields";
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
  const [examples, setExamples] = useState<string[]>(() => {
    // 배포 중 옛 백엔드 응답에는 examples가 없을 수 있다(OpinionCard와 같은 대비)
    const saved = opinion.examples ?? [];
    return saved.length > 0 ? saved : [""];
  });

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
          examples: examplesToSend(examples),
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
      <ExampleFields examples={examples} error={error?.fieldMessage("examples")} onChange={setExamples} />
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
