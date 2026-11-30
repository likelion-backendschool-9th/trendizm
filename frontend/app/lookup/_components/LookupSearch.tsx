"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useState, type FormEvent } from "react";
import AiSearch from "@/app/lookup/_components/AiSearch";
import styles from "@/app/lookup/_components/LookupSearch.module.css";
import Icon from "@/components/Icon";

// 밈 검색 입력 화면의 본문. 검색 방식(AI 검색 / 직접 검색)을 고르고 그 방식의 입력을 보여 준다.
// 방식을 바꿔도 주소는 그대로 두고 화면 상태만 바꾼다. 처음 방식은 주소(?mode=manual)로 정한다.

type Mode = "ai" | "manual";

export default function LookupSearch() {
  const searchParams = useSearchParams();
  const initialWord = searchParams.get("q")?.trim() ?? "";
  const [mode, setMode] = useState<Mode>(searchParams.get("mode") === "manual" ? "manual" : "ai");
  /** AI 검색에서 "직접 검색으로 등록"을 누르면 넘겨받는 단어 */
  const [manualWord, setManualWord] = useState("");
  /** AI와 대화 중이면 제목을 줄여 대화에 자리를 내준다 */
  const [talking, setTalking] = useState(initialWord !== "");

  return (
    <div className={styles.root} data-talking={talking ? "" : undefined}>
      <header className={styles.head}>
        <h1 className={styles.title}>확인이 필요한 밈을 검색하세요</h1>
        <p className={styles.desc}>
          {mode === "ai"
            ? "단어만 입력하세요. AI가 몇 가지를 물어본 뒤, 그 말이 쓰인 곳과 뜻을 찾아 드려요."
            : "그 말을 본 사이트 주소와 단어를 함께 넣으면 더 정확하게 찾을 수 있어요."}
        </p>
      </header>

      <div className={`segmented ${styles.modes}`} role="group" aria-label="검색 방식">
        <button type="button" className="segment" aria-pressed={mode === "ai"} onClick={() => setMode("ai")}>
          <Icon name="sparkle" size={16} /> AI 검색
        </button>
        <button type="button" className="segment" aria-pressed={mode === "manual"} onClick={() => setMode("manual")}>
          <Icon name="link" size={16} /> 직접 검색
        </button>
      </div>

      {mode === "ai" ? (
        // 헤더 검색창으로 다른 단어를 넣고 다시 오면(?q=가 바뀌면) 대화를 처음부터 다시 시작한다
        <AiSearch
          key={initialWord}
          initialWord={initialWord}
          onTalkingChange={setTalking}
          onUseManual={(word) => {
            setManualWord(word);
            setTalking(false);
            setMode("manual");
          }}
        />
      ) : (
        <ManualSearch key={manualWord} initialWord={manualWord} />
      )}
    </div>
  );
}

/** 직접 검색: 사이트 주소와 단어를 함께 넣는다 (와이어프레임의 기존 방식) */
function ManualSearch({ initialWord }: { initialWord: string }) {
  const router = useRouter();

  // TODO: 검색 요청 연결 후 /lookup/[slug]로 이동. 지금은 요청 없이 결과 화면으로만 간다.
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const word = String(new FormData(event.currentTarget).get("word") ?? "").trim();
    if (word) {
      router.push(`/lookup/${encodeURIComponent(word)}`);
    }
  }

  return (
    <form className={`card ${styles.manual}`} onSubmit={submit}>
      <label className="field">
        <span className="field-label">사이트 주소</span>
        <input className="input" type="url" name="url" placeholder="피드·동영상·게시물의 링크를 붙여넣으세요" />
      </label>
      <label className="field">
        <span className="field-label">단어</span>
        <input
          className="input"
          type="text"
          name="word"
          defaultValue={initialWord}
          placeholder="궁금한 밈이나 단어를 입력하세요"
          required
        />
      </label>
      <button type="submit" className="btn btn-primary btn-lg btn-block">
        단어 검색
      </button>
    </form>
  );
}
