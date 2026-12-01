"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import styles from "@/app/lookup/_components/AiSearch.module.css";
import { AI_QUESTIONS, POPULAR_WORDS, sampleCandidates, type AiCandidate } from "@/app/lookup/_lib/aiSample";
import Icon from "@/components/Icon";

// AI 검색(와이어프레임에 없던 새 방식).
// 1) 단어만 입력한다 → 2) AI가 질문을 하나씩 하고 알약으로 답한다 → 3) 가장 맞는 사이트 주소 후보와
// 그 주소에 등록된 단어를 보여 준다 → 단어를 누르면 밈 검색 결과(/lookup/[slug])로 간다.
// 질문과 후보는 예시 데이터(_lib/aiSample.ts)다.
// TODO(lookup): AI 질문 생성·후보 검색 API 연결. 연결하면 아래 SEARCH_DELAY_MS와 setTimeout을 지운다.

/** 후보를 찾는 동안의 화면을 보이려고 잠깐 기다리는 시간. API를 연결하면 지운다 */
const SEARCH_DELAY_MS = 900;

type AiSearchProps = {
  /** 주소(?q=)로 받은 단어. 있으면 바로 질문을 시작한다 */
  initialWord: string;
  /** 대화가 시작되거나 끝나면 알린다(부모가 화면 제목을 줄인다) */
  onTalkingChange: (talking: boolean) => void;
  /** "직접 검색으로 등록"을 누르면 단어를 넘긴다 */
  onUseManual: (word: string) => void;
};

export default function AiSearch({ initialWord, onTalkingChange, onUseManual }: AiSearchProps) {
  const [word, setWord] = useState(initialWord);
  /** 질문 순서대로 고른 답. 길이가 질문 수와 같아지면 후보를 찾는다 */
  const [answers, setAnswers] = useState<string[]>([]);
  const [candidates, setCandidates] = useState<AiCandidate[] | null>(null);
  const endRef = useRef<HTMLDivElement>(null);

  const answered = answers.length;
  const finished = word !== "" && answered === AI_QUESTIONS.length;

  // 답을 다 고르면 후보를 찾는다
  useEffect(() => {
    if (!finished) return;
    const timer = setTimeout(() => setCandidates(sampleCandidates(word)), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [finished, word]);

  // 새 질문이나 결과가 나오면 그 자리로 화면을 내린다
  useEffect(() => {
    if (answered > 0 || candidates) {
      endRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
    }
  }, [answered, candidates]);

  function start(nextWord: string) {
    const trimmed = nextWord.trim();
    if (!trimmed) return;
    setWord(trimmed);
    setAnswers([]);
    setCandidates(null);
    onTalkingChange(true);
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    start(String(new FormData(event.currentTarget).get("word") ?? ""));
  }

  function restart() {
    setWord("");
    setAnswers([]);
    setCandidates(null);
    onTalkingChange(false);
  }

  /** 단어는 그대로 두고 질문을 처음부터 다시 답한다 */
  function reanswer() {
    setAnswers([]);
    setCandidates(null);
  }

  /** 이미 답한 질문을 다시 누르면 그 질문부터 다시 답한다 */
  function answer(questionIndex: number, option: string) {
    setCandidates(null);
    setAnswers((previous) => [...previous.slice(0, questionIndex), option]);
  }

  // 단어를 넣기 전: 큰 입력창과 많이 찾는 밈
  if (word === "") {
    return (
      <div className={styles.start}>
        <form className={styles.prompt} onSubmit={submit}>
          <Icon name="sparkle" size={22} className={styles.promptIcon} />
          <input
            type="text"
            name="word"
            aria-label="궁금한 밈이나 단어"
            placeholder="궁금한 밈이나 단어를 입력하세요"
            autoComplete="off"
            required
          />
          <button type="submit" className="btn btn-primary btn-icon btn-pill" aria-label="AI 검색 시작">
            <Icon name="arrow-right" size={18} strokeWidth={2} />
          </button>
        </form>
        <div className={styles.popular}>
          <span className={styles.popularLabel}>많이 찾는 밈</span>
          <ul className="chip-group">
            {POPULAR_WORDS.map((popular) => (
              <li key={popular}>
                <button type="button" className="chip chip-sm" onClick={() => start(popular)}>
                  {popular}
                </button>
              </li>
            ))}
          </ul>
        </div>
      </div>
    );
  }

  return (
    <div className={styles.thread} aria-live="polite">
      {/* 내가 넣은 단어 */}
      <div className={styles.mine}>
        <p className={styles.bubble}>{word}</p>
        <button type="button" className="action" onClick={restart}>
          <Icon name="edit" size={14} strokeWidth={2} /> 다른 단어로 검색
        </button>
      </div>

      {/* AI의 질문. 답한 질문과 지금 답할 질문까지만 보인다 */}
      {AI_QUESTIONS.slice(0, Math.min(answered + 1, AI_QUESTIONS.length)).map((question, index) => (
        <section key={question.id} className={styles.turn}>
          <AiLabel>
            질문 {index + 1} / {AI_QUESTIONS.length}
          </AiLabel>
          <h2 className={styles.question}>
            {index === 0 ? `‘${word}’, ` : ""}
            {question.title}
          </h2>
          <ul className="chip-group">
            {question.options.map((option) => (
              <li key={option}>
                <button
                  type="button"
                  className="chip"
                  aria-pressed={answers[index] === option}
                  onClick={() => answer(index, option)}
                >
                  {option}
                </button>
              </li>
            ))}
          </ul>
        </section>
      ))}

      {/* 후보를 찾는 중 */}
      {finished && !candidates && (
        <section className={styles.turn} role="status">
          <AiLabel>후보를 찾는 중</AiLabel>
          <div className={styles.loading}>
            <span className={`skeleton ${styles.loadingLine}`} />
            <span className={`skeleton ${styles.loadingLine}`} />
            <span className={`skeleton ${styles.loadingLine}`} />
          </div>
        </section>
      )}

      {/* 결과: 사이트 주소 후보와 그 주소에 등록된 단어 */}
      {candidates && (
        <section className={styles.turn}>
          <AiLabel>검색 결과</AiLabel>
          <h2 className={styles.question}>답변과 가장 가까운 곳 {candidates.length}군데를 찾았어요</h2>
          <p className={styles.resultDesc}>
            사이트 주소마다 그곳에 등록된 단어를 모았어요. 단어를 누르면 사람들이 남긴 뜻과 의견을 볼 수 있어요.
          </p>
          <ol className={styles.candidates}>
            {candidates.map((candidate, index) => (
              <li key={candidate.id} className={`card ${styles.candidate}`}>
                <header className={styles.candidateHead}>
                  <span className={`rank ${styles.candidateRank}`}>{index + 1}</span>
                  <div className={styles.candidateSite}>
                    <p className={styles.candidateTitle}>{candidate.contentTitle}</p>
                    <p className={styles.candidateUrl}>
                      <Icon name="globe" size={14} strokeWidth={2} />
                      <span>{candidate.siteName}</span>
                      <span className="truncate">{candidate.siteUrl}</span>
                    </p>
                  </div>
                  <div className={styles.match}>
                    <p className={`text-violet ${styles.matchValue}`}>
                      <span className="num">{candidate.match}</span>%
                    </p>
                    <p className={styles.matchLabel}>일치</p>
                  </div>
                </header>
                <p className={styles.reason}>{candidate.reason}</p>
                <ul className={styles.words} aria-label="이 주소에 등록된 단어">
                  {candidate.words.map((candidateWord) => (
                    <li key={candidateWord.word}>
                      <Link href={`/lookup/${encodeURIComponent(candidateWord.word)}`} className={styles.word}>
                        <span className={styles.wordName}>
                          {candidateWord.word}
                          {candidateWord.word === word && <span className="badge badge-ink">검색한 단어</span>}
                        </span>
                        <span className={`truncate ${styles.wordMeaning}`}>{candidateWord.meaning}</span>
                        <span className={styles.wordCount}>
                          <span className="num">의견 {candidateWord.opinionCount}개</span>
                          <Icon name="chevron-right" size={14} strokeWidth={2} />
                        </span>
                      </Link>
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ol>
          <div className={styles.after}>
            <p>찾는 곳이 없나요?</p>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onUseManual(word)}>
              <Icon name="link" size={14} strokeWidth={2} /> 사이트 주소를 넣어 직접 검색
            </button>
            <button type="button" className="btn btn-ghost btn-sm" onClick={reanswer}>
              <Icon name="refresh" size={14} strokeWidth={2} /> 답변 다시 고르기
            </button>
          </div>
        </section>
      )}
      <div ref={endRef} />
    </div>
  );
}

/** AI가 한 말 위에 붙이는 표시 */
function AiLabel({ children }: { children: ReactNode }) {
  return (
    <p className={styles.aiLabel}>
      <span className="badge badge-ai">
        <Icon name="sparkle" size={12} strokeWidth={2} /> AI
      </span>
      <span>{children}</span>
    </p>
  );
}
