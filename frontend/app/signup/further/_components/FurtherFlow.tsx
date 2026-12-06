"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import styles from "@/app/signup/further/_components/FurtherFlow.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 가입 직후 추가정보 입력의 화면 동작. 질문을 하나씩 보여 주고 알약으로 답을 받는다.
// - 다음: 그 질문의 최소 개수(min)를 골라야 누를 수 있다.
// - 건너뛰기: 그 질문의 답을 비우고 다음 질문으로 간다. 마지막 질문에서는 그대로 끝낸다.
// - 이전: 앞 질문으로 돌아간다. 골랐던 답은 남아 있다.
// - 완료(마지막 질문): 고른 답을 저장하고(PUT /api/members/me/further) 첫 화면으로 간다. 실패하면 이 화면에 남아 다시 누를 수 있다.
// 질문과 선택지는 백엔드 테이블에 있다(GET /api/members/me/further, #142). 전에 저장한 답이 있으면 골라 둔 채로 시작한다.

// 마이페이지 사용자화 정보 수정(/mypage/further)도 아래 타입과 toAnswers를 같이 쓴다
export type FurtherOption = { id: number; label: string };

/** 백엔드 FurtherQuestionInfo */
export type FurtherQuestion = {
  /** 질문 이름. 예: "ageGroup" */
  code: string;
  title: string;
  /** 질문 아래의 조건 안내. 예: "최소 5개 이상 선택해주세요." */
  hint: string;
  /** true면 여러 개, false면 하나만 고른다 */
  multiple: boolean;
  /** "다음"으로 넘어가려면 골라야 하는 최소 개수. 건너뛰기는 언제든 할 수 있다 */
  min: number;
  options: FurtherOption[];
};

/** 백엔드 MemberFurtherInfo */
export type MemberFurther = { questions: FurtherQuestion[]; selectedOptionIds: number[] };

/** 질문 code → 고른 선택지 id들 */
export type Answers = Record<string, number[]>;

/** 저장해 둔 답(선택지 id 목록)을 질문별로 나눈다 */
export function toAnswers(further: MemberFurther): Answers {
  const selected = new Set(further.selectedOptionIds);
  return Object.fromEntries(
    further.questions.map((question) => [
      question.code,
      question.options.filter((option) => selected.has(option.id)).map((option) => option.id),
    ]),
  );
}

export default function FurtherFlow() {
  const [further, setFurther] = useState<MemberFurther | null>(null);
  const [loadFailed, setLoadFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<MemberFurther>("/api/members/me/further")
      .then((loaded) => {
        if (active) {
          setFurther(loaded);
        }
      })
      .catch(() => {
        if (active) {
          setLoadFailed(true);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  // 질문이 비어 와도(첫 배포 직후 서버가 질문을 채우기 전 등) 빈 화면 오류 대신 같은 안내를 보여 준다
  if (loadFailed || further?.questions.length === 0) {
    return (
      <main className={`container-medium ${styles.page} ${styles.state}`}>
        <p className="text-danger">질문을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>
        <Link href="/" className="section-more">
          첫 화면으로 <Icon name="chevron-right" size={14} strokeWidth={2} />
        </Link>
      </main>
    );
  }
  if (!further) {
    return <main className={`container-medium ${styles.page} ${styles.state}`}>불러오는 중…</main>;
  }
  return <FurtherSteps questions={further.questions} initialAnswers={toAnswers(further)} />;
}

function FurtherSteps({ questions, initialAnswers }: { questions: FurtherQuestion[]; initialAnswers: Answers }) {
  const router = useRouter();
  const [step, setStep] = useState(0);
  const [answers, setAnswers] = useState<Answers>(initialAnswers);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);

  const total = questions.length;
  const question = questions[step];
  const selected = answers[question.code] ?? [];
  const isLast = step === total - 1;
  const remaining = Math.max(question.min - selected.length, 0);

  function toggle(optionId: number) {
    setAnswers((previous) => {
      const current = previous[question.code] ?? [];
      const next = !question.multiple
        ? [optionId]
        : current.includes(optionId)
          ? current.filter((value) => value !== optionId)
          : [...current, optionId];
      return { ...previous, [question.code]: next };
    });
  }

  async function finish(finalAnswers: Answers) {
    if (saving) {
      return;
    }
    setSaving(true);
    setSaveError(null);
    try {
      await apiFetch("/api/members/me/further", {
        method: "PUT",
        body: { optionIds: Object.values(finalAnswers).flat() },
      });
      router.push("/");
    } catch (error) {
      setSaveError(
        error instanceof ApiError && error.status < 500
          ? error.message
          : "저장하지 못했어요. 잠시 후 다시 시도해 주세요.",
      );
      setSaving(false);
    }
  }

  function goNext() {
    if (isLast) {
      void finish(answers);
    } else {
      setStep(step + 1);
    }
  }

  function skip() {
    const next = { ...answers, [question.code]: [] };
    setAnswers(next);
    if (isLast) {
      // 상태가 바뀌기 전에 저장하므로, 건너뛴 마지막 질문의 답을 뺀 값을 넘긴다
      void finish(next);
    } else {
      setStep(step + 1);
    }
  }

  return (
    <main className={styles.page}>
      <header className={`container-medium ${styles.top}`}>
        <div className={styles.topRow}>
          <h1 className={styles.step}>
            추가 정보 입력
            <span className="num">
              <b>{step + 1}</b> / {total}
            </span>
          </h1>
          {/* 저장하지 않고 첫 화면으로 간다. */}
          <Link href="/" className="section-more">
            지금은 건너뛰기 <Icon name="chevron-right" size={14} strokeWidth={2} />
          </Link>
        </div>
        <div
          className={styles.progress}
          role="progressbar"
          aria-label="진행 정도"
          aria-valuemin={1}
          aria-valuemax={total}
          aria-valuenow={step + 1}
        >
          <span className={styles.progressFill} style={{ width: `${((step + 1) / total) * 100}%` }} />
        </div>
      </header>

      {/* 질문이 바뀌면 fieldset을 새로 그려 스크린 리더가 새 질문을 읽게 한다 */}
      <fieldset key={question.code} className={`container-medium ${styles.question}`}>
        <legend className={styles.title}>{question.title}</legend>
        <p className={styles.hint}>{question.hint}</p>
        <div className={`chip-group ${styles.options}`}>
          {question.options.map((option) => (
            <label key={option.id} className="chip chip-lg">
              <input
                type={question.multiple ? "checkbox" : "radio"}
                name={question.code}
                value={option.id}
                checked={selected.includes(option.id)}
                onChange={() => toggle(option.id)}
              />
              {option.label}
            </label>
          ))}
        </div>
      </fieldset>

      <footer className={styles.bar}>
        <div className={`container-medium ${styles.barInner}`}>
          <button
            type="button"
            className="btn btn-ghost"
            onClick={() => setStep(step - 1)}
            // 첫 질문에서는 자리만 차지하고 보이지 않는다(버튼들이 좌우로 움직이지 않게)
            style={{ visibility: step === 0 ? "hidden" : undefined }}
          >
            <Icon name="chevron-left" size={16} strokeWidth={2} /> 이전
          </button>
          <p className={styles.status} aria-live="polite" data-done={selected.length > 0 && remaining === 0 ? "" : undefined}>
            {/* 저장 오류는 완료 버튼이 있는 마지막 질문에서만 보인다. 이전으로 돌아가면 고른 개수가 다시 보인다 */}
            {saveError && isLast ? (
              <span className="text-danger">{saveError}</span>
            ) : selected.length === 0 ? (
              "아직 고르지 않았어요"
            ) : remaining > 0 ? (
              <>
                <b className="num">{selected.length}개</b> 선택 · {remaining}개 더 골라 주세요
              </>
            ) : (
              <>
                <b className="num">{selected.length}개</b> 선택
              </>
            )}
          </p>
          <div className={styles.barActions}>
            <button type="button" className="btn btn-ghost" onClick={skip} disabled={saving}>
              건너뛰기
            </button>
            <button
              type="button"
              className={`btn btn-primary ${styles.next}`}
              disabled={remaining > 0 || saving}
              onClick={goNext}
            >
              {isLast ? (saving ? "저장 중…" : "완료") : "다음"}
            </button>
          </div>
        </div>
      </footer>
    </main>
  );
}
