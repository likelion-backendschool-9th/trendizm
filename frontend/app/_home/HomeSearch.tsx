"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { MAX_QUESTION_LENGTH, savePendingQuestion } from "@/app/chat/_lib/pendingQuestion";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";
import { lookupHref } from "@/lib/lookupLinks";

// 메인페이지의 검색 상자. 아래 구간 선택으로 검색 방식 세 가지를 고른다.
// 검색 자체는 밈 검색 화면(/lookup)과 챗봇(/chat)이 한다. 여기서는 방식에 맞는 주소로 보내기만 한다.
// - 단어 검색, 링크로 검색: 밈 검색의 "직접 검색"과 같다. 단어가 있으면 그 단어의 결과 화면(/lookup/[slug])으로,
//   없으면 직접 검색 입력 화면(/lookup?mode=manual)으로 간다.
// - AI에게 묻기: 질문을 챗봇 화면(/chat)에 넘기면 바로 이어서 답한다. 로그인하지 않았으면 로그인한 뒤 이어진다.

type Mode = "word" | "link" | "ai";

const MODES: { mode: Mode; label: string; placeholder: string; inputLabel: string }[] = [
  { mode: "word", label: "단어 검색", placeholder: "궁금한 밈이나 단어를 입력하세요", inputLabel: "검색어" },
  { mode: "link", label: "링크로 검색", placeholder: "피드·동영상·게시물 링크를 붙여넣으세요", inputLabel: "링크" },
  { mode: "ai", label: "AI에게 묻기", placeholder: "예: 고양이가 춤추는 그 밈 뭐더라?", inputLabel: "AI에게 물어볼 내용" },
];

export default function HomeSearch() {
  const router = useRouter();
  const [mode, setMode] = useState<Mode>("word");
  const current = MODES.find((item) => item.mode === mode) ?? MODES[0];

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const query = String(form.get("q") ?? "").trim();

    if (mode === "ai") {
      if (query) {
        savePendingQuestion(query);
      }
      router.push("/chat");
      return;
    }
    // 링크로 검색은 단어를 따로 받는다(단어가 필수라서). 링크는 그 출처의 문서를 먼저 보여 주는 데 쓴다
    const word = mode === "link" ? String(form.get("word") ?? "").trim() : query;
    // 링크와 함께 찾는 검색은 인기 검색어에 세지 않는다(백엔드도 세지 않는다). 단어만 넣은 검색에 from=search를 붙인다.
    // 링크로 검색에서 링크를 비웠으면 단어만 넣은 검색과 같다(밈 검색 화면의 직접 검색과 같은 동작)
    router.push(
      word ? lookupHref(word, mode === "link" && query ? { url: query } : { from: "search" }) : "/lookup?mode=manual",
    );
  }

  return (
    <form className={styles.qbox} role="search" onSubmit={submit}>
      <div className={styles.qrow}>
        <Icon name="search" size={18} />
        <input
          // 방식을 바꾸면 입력한 내용을 비운다(단어와 링크는 서로 다른 값이다)
          key={mode}
          type="text"
          name="q"
          inputMode={mode === "link" ? "url" : undefined}
          placeholder={current.placeholder}
          aria-label={current.inputLabel}
          maxLength={mode === "ai" ? MAX_QUESTION_LENGTH : undefined}
          autoComplete="off"
        />
        <button type="submit" className="b-btn b-btn-pri">
          검색
        </button>
      </div>
      {mode === "link" && (
        <div className={styles.word2}>
          <input type="text" name="word" placeholder="단어도 함께 입력하세요 (필수)" aria-label="단어" autoComplete="off" />
        </div>
      )}
      <div className={styles.qfoot}>
        <div className="b-seg" role="group" aria-label="검색 방식">
          {MODES.map((item) => (
            <button key={item.mode} type="button" aria-pressed={mode === item.mode} onClick={() => setMode(item.mode)}>
              {item.label}
            </button>
          ))}
        </div>
        <span className="b-mut b-fs-meta">
          {mode === "ai"
            ? "로그인이 필요해요. 질문은 Google Gemini로 전송되니 개인정보는 입력하지 마세요"
            : "단어는 필수, 링크는 출처를 좁힐 때 써요"}
        </span>
      </div>
    </form>
  );
}
