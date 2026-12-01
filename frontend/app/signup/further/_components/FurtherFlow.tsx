"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import styles from "@/app/signup/further/_components/FurtherFlow.module.css";
import { FURTHER_QUESTIONS } from "@/app/signup/further/questions";
import Icon from "@/components/Icon";

// 가입 직후 추가정보 입력의 화면 동작. 질문을 하나씩 보여 주고 알약으로 답을 받는다.
// - 다음: 그 질문의 최소 개수(min)를 골라야 누를 수 있다.
// - 건너뛰기: 그 질문의 답을 비우고 다음 질문으로 간다. 마지막 질문에서는 그대로 끝낸다.
// - 이전: 앞 질문으로 돌아간다. 골랐던 답은 남아 있다.
// - 완료(마지막 질문): 가입 단계를 끝내고 첫 화면으로 간다.

/** 질문 name → 고른 답들 */
type Answers = Record<string, string[]>;

export default function FurtherFlow() {
  const router = useRouter();
  const [step, setStep] = useState(0);
  const [answers, setAnswers] = useState<Answers>({});

  const total = FURTHER_QUESTIONS.length;
  const question = FURTHER_QUESTIONS[step];
  const selected = answers[question.name] ?? [];
  const isLast = step === total - 1;
  const remaining = Math.max(question.min - selected.length, 0);

  function toggle(option: string) {
    setAnswers((previous) => {
      const current = previous[question.name] ?? [];
      const next = !question.multiple
        ? [option]
        : current.includes(option)
          ? current.filter((value) => value !== option)
          : [...current, option];
      return { ...previous, [question.name]: next };
    });
  }

  function finish() {
    // TODO: 취향 저장 요청 연결 후 첫 화면으로 이동. 보낼 값은 answers에서 빈 답을 뺀 것이다.
    router.push("/");
  }

  function goNext() {
    if (isLast) {
      finish();
    } else {
      setStep(step + 1);
    }
  }

  function skip() {
    setAnswers((previous) => ({ ...previous, [question.name]: [] }));
    goNext();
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
      <fieldset key={question.name} className={`container-medium ${styles.question}`}>
        <legend className={styles.title}>{question.title}</legend>
        <p className={styles.hint}>{question.hint}</p>
        <div className={`chip-group ${styles.options}`}>
          {question.options.map((option) => (
            <label key={option} className="chip chip-lg">
              <input
                type={question.multiple ? "checkbox" : "radio"}
                name={question.name}
                value={option}
                checked={selected.includes(option)}
                onChange={() => toggle(option)}
              />
              {option}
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
            {selected.length === 0 ? (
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
            <button type="button" className="btn btn-ghost" onClick={skip}>
              건너뛰기
            </button>
            <button type="button" className={`btn btn-primary ${styles.next}`} disabled={remaining > 0} onClick={goNext}>
              {isLast ? "완료" : "다음"}
            </button>
          </div>
        </div>
      </footer>
    </main>
  );
}
