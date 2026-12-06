"use client";

import { useEffect, useState } from "react";
import styles from "@/app/mypage/further/page.module.css";
import {
  toAnswers,
  type Answers,
  type FurtherQuestion,
  type MemberFurther,
} from "@/app/signup/further/_components/FurtherFlow";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 사용자화 정보 수정 폼(/mypage/further). 가입 직후 입력과 같은 질문·선택지(GET /api/members/me/further)를 한 화면에 펼친다.
// - 고르지 않은 질문은 비워 둘 수 있다(가입 때 건너뛰기와 같다). 하나만 고르는 질문은 "비우기"로 비운다.
// - 고르기 시작한 질문은 최소 개수(min)를 채워야 저장할 수 있다(가입 때 "다음"과 같은 기준).
// - 저장하면 모든 질문의 답을 한 번에 보낸다(PUT). 바꾼 것이 없으면 저장 버튼이 꺼진다.

/** 답을 비교하려고 질문 순서대로 한 줄로 만든다 */
function signature(questions: FurtherQuestion[], answers: Answers) {
  return JSON.stringify(questions.map((question) => [...(answers[question.code] ?? [])].sort((a, b) => a - b)));
}

export default function FurtherForm() {
  const [further, setFurther] = useState<MemberFurther | null>(null);
  const [loadFailed, setLoadFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<MemberFurther>("/api/members/me/further").then(
      (loaded) => {
        if (active) setFurther(loaded);
      },
      () => {
        if (active) setLoadFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, []);

  if (loadFailed || further?.questions.length === 0) {
    return (
      <div className="card">
        <p className={`text-danger ${styles.state}`}>질문을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>
      </div>
    );
  }
  if (!further) {
    return (
      <div className="card">
        <p className={styles.state}>불러오는 중…</p>
      </div>
    );
  }
  return <FurtherFields questions={further.questions} initialAnswers={toAnswers(further)} />;
}

function FurtherFields({ questions, initialAnswers }: { questions: FurtherQuestion[]; initialAnswers: Answers }) {
  const [answers, setAnswers] = useState<Answers>(initialAnswers);
  /** 서버에 저장된 답. 바꾼 것이 있는지 이것과 비교한다 */
  const [savedAnswers, setSavedAnswers] = useState<Answers>(initialAnswers);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  /** 방금 저장했는지. 다시 고치기 시작하면 지운다 */
  const [justSaved, setJustSaved] = useState(false);

  const changed = signature(questions, answers) !== signature(questions, savedAnswers);
  // 고르기 시작했는데 최소 개수를 채우지 못한 질문
  const short = questions.filter((question) => {
    const count = answers[question.code]?.length ?? 0;
    return count > 0 && count < question.min;
  });

  function update(code: string, next: number[]) {
    setAnswers((previous) => ({ ...previous, [code]: next }));
    setJustSaved(false);
    setError(null);
  }

  function toggle(question: FurtherQuestion, optionId: number) {
    const current = answers[question.code] ?? [];
    if (!question.multiple) {
      update(question.code, [optionId]);
    } else {
      update(
        question.code,
        current.includes(optionId) ? current.filter((value) => value !== optionId) : [...current, optionId],
      );
    }
  }

  async function save() {
    if (saving || !changed || short.length > 0) return;
    setSaving(true);
    setError(null);
    try {
      const result = await apiFetch<MemberFurther>("/api/members/me/further", {
        method: "PUT",
        body: { optionIds: Object.values(answers).flat() },
      });
      // 서버가 저장한 답으로 맞춘다("응답하지 않음"류 선택지 처리 등이 화면과 다를 수 있다)
      const stored = toAnswers(result);
      setAnswers(stored);
      setSavedAnswers(stored);
      setJustSaved(true);
    } catch (caught) {
      setError(
        caught instanceof ApiError && caught.status < 500
          ? caught.message
          : "저장하지 못했어요. 잠시 후 다시 시도해 주세요.",
      );
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className={`card ${styles.form}`}>
      {questions.map((question) => {
        const selected = answers[question.code] ?? [];
        const remaining = selected.length > 0 ? Math.max(question.min - selected.length, 0) : 0;
        return (
          <fieldset key={question.code} className={styles.question} disabled={saving}>
            {/* legend는 fieldset의 첫 자식이어야 질문 제목으로 읽힌다 */}
            <legend className={styles.title}>{question.title}</legend>
            {/* 하나만 고르는 질문은 다시 눌러도 풀리지 않으므로 비우는 버튼을 둔다 */}
            {selected.length > 0 && (
              <button
                type="button"
                className={`btn btn-ghost btn-sm ${styles.clear}`}
                onClick={() => update(question.code, [])}
              >
                비우기
              </button>
            )}
            <p className={styles.hint}>{question.hint}</p>
            <div className={`chip-group ${styles.options}`}>
              {question.options.map((option) => (
                <label key={option.id} className="chip chip-lg">
                  <input
                    type={question.multiple ? "checkbox" : "radio"}
                    name={question.code}
                    value={option.id}
                    checked={selected.includes(option.id)}
                    onChange={() => toggle(question, option.id)}
                  />
                  {option.label}
                </label>
              ))}
            </div>
            {remaining > 0 && (
              <p className={`text-danger ${styles.short}`}>
                <b className="num">{selected.length}개</b> 선택 · {remaining}개 더 골라 주세요
              </p>
            )}
          </fieldset>
        );
      })}

      <div className={styles.foot}>
        <p className={styles.status} aria-live="polite">
          {error ? (
            <span className="text-danger">{error}</span>
          ) : justSaved ? (
            <span className={`text-mint ${styles.saved}`}>저장했어요.</span>
          ) : short.length > 0 ? (
            <span className="text-danger">최소 개수를 채우지 못한 질문이 있어요.</span>
          ) : null}
        </p>
        <button
          type="button"
          className="btn btn-primary"
          disabled={saving || !changed || short.length > 0}
          onClick={() => void save()}
        >
          {saving ? "저장 중…" : "변경사항 저장"}
        </button>
      </div>
    </div>
  );
}
