"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useState, type FormEvent } from "react";
import AiSearch from "@/app/lookup/_components/AiSearch";
import styles from "@/app/lookup/_components/LookupSearch.module.css";
import Icon from "@/components/Icon";
import { lookupHref } from "@/lib/lookupLinks";

// 밈 검색 입력 화면의 본문. 검색 방식(AI에게 묻기 / 직접 검색)을 고르고 그 방식의 입력을 보여 준다.
// 방식을 바꿔도 주소는 그대로 두고 화면 상태만 바꾼다. 처음 방식은 주소(?mode=manual)로 정한다.

type Mode = "ai" | "manual";

export default function LookupSearch() {
  const searchParams = useSearchParams();
  const [mode, setMode] = useState<Mode>(searchParams.get("mode") === "manual" ? "manual" : "ai");

  return (
    <div className={styles.root}>
      <header className={styles.head}>
        <h1 className={styles.title}>확인이 필요한 밈을 검색하세요</h1>
        <p className={styles.desc}>
          {mode === "ai"
            ? "단어를 몰라도 괜찮아요. 문장으로 물어보면 AI가 등록된 문서를 찾아 답해 드려요."
            : "그 말을 본 사이트 주소와 단어를 함께 넣으면 더 정확하게 찾을 수 있어요."}
        </p>
      </header>

      <div className={`segmented ${styles.modes}`} role="group" aria-label="검색 방식">
        <button type="button" className="segment" aria-pressed={mode === "ai"} onClick={() => setMode("ai")}>
          <Icon name="sparkle" size={16} /> AI에게 묻기
        </button>
        <button type="button" className="segment" aria-pressed={mode === "manual"} onClick={() => setMode("manual")}>
          <Icon name="link" size={16} /> 직접 검색
        </button>
      </div>

      {mode === "ai" ? <AiSearch /> : <ManualSearch />}
    </div>
  );
}

/** 직접 검색: 사이트 주소와 단어를 함께 넣는다 (와이어프레임의 기존 방식) */
function ManualSearch() {
  const router = useRouter();

  // 검색은 결과 화면이 한다. 사이트 주소를 넣었으면 그 출처의 문서를 먼저 보여 준다
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const word = String(form.get("word") ?? "").trim();
    const url = String(form.get("url") ?? "").trim();
    if (word) {
      // 사이트 주소 없이 단어만 넣은 검색만 인기 검색어에 센다(from=search)
      router.push(lookupHref(word, url ? { url } : { from: "search" }));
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
