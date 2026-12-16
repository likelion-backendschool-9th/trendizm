"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import styles from "@/app/lookup/[slug]/new/page.module.css";
import resultStyles from "@/app/lookup/[slug]/page.module.css";
import SourceCard from "@/app/lookup/_components/SourceCard";
import type { Meme, MemeOpinion } from "@/app/lookup/_lib/types";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { lookupHref, withHttps } from "@/lib/lookupLinks";

type OpinionFormProps = {
  word: string;
  /** 있는 문서에 쓰면 그 문서. null이면 출처를 함께 받는다 */
  meme: Meme | null;
  initialSourceUrl: string;
  /** "취소"로 돌아갈 주소 */
  backHref: string;
};

// 의견 쓰기 폼.
// - 있는 문서: POST /api/lookup/memes/{id}/interpretations
// - 새 출처: POST /api/lookup/interpretations (같은 단어·출처의 문서가 이미 있으면 거기에 붙는다)
// 쓰다가 로그인이 풀려 내용을 잃지 않게, 처음 열 때 로그인 여부를 먼저 확인한다.
export default function OpinionForm({ word, meme, initialSourceUrl, backHref }: OpinionFormProps) {
  const router = useRouter();
  const formId = useId();
  const [error, setError] = useState<ApiError | null>(null);
  const [sourceError, setSourceError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [examples, setExamples] = useState<string[]>([""]);
  /** 이 화면을 보고 있는지. 다른 화면으로 옮기면 Next가 이 화면을 숨기면서 effect를 정리한다 */
  const visibleRef = useRef(false);

  useEffect(() => {
    visibleRef.current = true;
    return () => {
      visibleRef.current = false;
    };
  }, []);

  useEffect(() => {
    // 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다
    apiFetch("/api/auth/me").catch(() => {});
  }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const text = (name: string) => String(form.get(name) ?? "").trim();

    setError(null);
    setSourceError(null);
    const sourceUrl = withHttps(text("sourceUrl"));
    if (!meme && !isWebUrl(sourceUrl)) {
      setSourceError("링크를 다시 확인해 주세요. 예: https://youtu.be/abc");
      return;
    }

    setSubmitting(true);
    const opinion = {
      meaning: text("meaning"),
      content: text("content"),
      examples: examples.map((example) => example.trim()).filter((example) => example.length > 0),
    };
    try {
      const created = meme
        ? await apiFetch<MemeOpinion>(`/api/lookup/memes/${meme.id}/interpretations`, { method: "POST", body: opinion })
        : await apiFetch<MemeOpinion>("/api/lookup/interpretations", {
            method: "POST",
            body: { ...opinion, word, sourceUrl, title: text("title") },
          });
      // Next가 이 페이지 상태를 기억해 두므로, 다시 들어왔을 때 빈 폼이 보이도록 초기화한다
      formElement.reset();
      setExamples([""]);
      setSubmitting(false);
      // 등록되는 사이 다른 화면으로 옮겼으면 끌고 오지 않는다
      if (visibleRef.current) {
        // 최신순으로 열어 방금 쓴 의견이 맨 위에 보이게 한다. 뒤로 가기로 폼에 돌아오지 않게 replace를 쓴다
        router.replace(lookupHref(word, { meme: created.memeId, sort: "latest" }));
      }
      // 기억해 둔 결과 화면도 새로 받게 한다. 하지 않으면 뒤로 갔을 때 방금 쓴 의견이 없다
      router.refresh();
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught);
      }
      setSubmitting(false);
    }
  }

  const sourceMessage = sourceError ?? error?.fieldMessage("sourceUrl");
  const formMessage = error && messageOf(error, meme !== null);

  return (
    // 의견 상세와 같은 배치: 왼쪽에 콘텐츠 정보, 오른쪽에 의견. 새 출처면 왼쪽 자리에서 출처를 받는다
    <div className={resultStyles.layout}>
      <div className={resultStyles.source}>
        {meme ? (
          <SourceCard meme={meme} showActions={false} />
        ) : (
          <section aria-label="콘텐츠 정보" className={`card ${styles.newSource}`}>
            {/* 폼 밖에 있지만 form으로 이어서 함께 보낸다 */}
            <label className="field">
              <span className="field-label">사이트 주소</span>
              <input
                className="input"
                form={formId}
                name="sourceUrl"
                inputMode="url"
                defaultValue={initialSourceUrl}
                required
                maxLength={500}
                placeholder="이 단어를 본 게시물의 링크"
                aria-invalid={sourceMessage ? true : undefined}
              />
              {sourceMessage && (
                <span role="alert" className="field-error">
                  {sourceMessage}
                </span>
              )}
            </label>
            <label className="field">
              <span className="field-label">컨텐츠 제목 (선택)</span>
              <input
                className="input"
                form={formId}
                name="title"
                maxLength={255}
                placeholder="예: 영상이나 게시물의 제목"
                aria-invalid={error?.fieldMessage("title") ? true : undefined}
              />
              {error?.fieldMessage("title") && <span className="field-error">{error.fieldMessage("title")}</span>}
            </label>
          </section>
        )}
      </div>

      <form id={formId} onSubmit={submit} className={`card ${styles.form}`}>
        <h2 className="section-title">의견 쓰기</h2>
        {formMessage && (
          <p role="alert" className="notice notice-danger">
            {formMessage}
          </p>
        )}

        <label className="field">
          <span className="field-label">뜻</span>
          <input
            className="input"
            name="meaning"
            required
            maxLength={100}
            placeholder="한 줄로 적어 주세요"
            aria-invalid={error?.fieldMessage("meaning") ? true : undefined}
          />
          {error?.fieldMessage("meaning") && <span className="field-error">{error.fieldMessage("meaning")}</span>}
        </label>
        <label className="field">
          <span className="field-label">설명</span>
          <textarea
            className={`textarea ${styles.content}`}
            name="content"
            required
            maxLength={5000}
            placeholder="어디서 나온 말인지, 어떨 때 쓰는지, 사용 예시를 함께 적어 주세요"
            aria-invalid={error?.fieldMessage("content") ? true : undefined}
          />
          {error?.fieldMessage("content") && <span className="field-error">{error.fieldMessage("content")}</span>}
        </label>
        <ExampleFields
          examples={examples}
          error={error?.fieldMessage("examples")}
          onChange={(index, value) =>
            setExamples((current) => current.map((example, i) => (i === index ? value : example)))
          }
          onAdd={() => setExamples((current) => (current.length >= 3 ? current : [...current, ""]))}
          onRemove={(index) => setExamples((current) => current.filter((_, i) => i !== index))}
        />

        <div className={styles.actions}>
          <Link href={backHref} className="btn btn-secondary">
            취소
          </Link>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? "등록 중..." : "등록하기"}
          </button>
        </div>
      </form>
    </div>
  );
}

/** 폼 위에 보일 오류. 칸 아래에 보이는 오류면 null */
function messageOf(error: ApiError, existingMeme: boolean): string | null {
  if (error.code === "MEME_NOT_FOUND") {
    return existingMeme
      ? "지금은 볼 수 없는 문서라 의견을 쓸 수 없어요."
      : "이 사이트 주소로는 의견을 쓸 수 없어요. 다른 주소로 써 주세요.";
  }
  const shownInField = ["sourceUrl", "title", "meaning", "content", "examples"].some((field) =>
    error.fieldMessage(field),
  );
  return shownInField ? null : (error.fieldMessage("word") ?? error.message);
}

function ExampleFields({
  examples,
  error,
  onChange,
  onAdd,
  onRemove,
}: {
  examples: string[];
  error?: string;
  onChange: (index: number, value: string) => void;
  onAdd: () => void;
  onRemove: (index: number) => void;
}) {
  return (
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
            aria-invalid={error ? true : undefined}
            onChange={(event) => onChange(index, event.target.value)}
          />
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => onRemove(index)}>
            삭제
          </button>
        </div>
      ))}
      {examples.length < 3 && (
        <button type="button" className="btn btn-secondary btn-sm" onClick={onAdd}>
          예문 추가
        </button>
      )}
      {error && (
        <span role="alert" className="field-error">
          {error}
        </span>
      )}
    </div>
  );
}

/** 접속할 수 있는 모양의 주소인지(점이 있는 도메인). 예: "유튜브 링크" → false */
function isWebUrl(value: string): boolean {
  return !/\s/.test(value) && URL.canParse(value) && new URL(value).hostname.includes(".");
}
