"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { getQuota, type ChatQuota } from "@/app/chat/_lib/chatApi";
import { MAX_QUESTION_LENGTH, savePendingQuestion } from "@/app/chat/_lib/pendingQuestion";
import styles from "@/app/lookup/_components/AiSearch.module.css";
import Icon from "@/components/Icon";
import { checkLogin } from "@/lib/api/loginCheck";
import { ApiError } from "@/lib/api/types";

// AI에게 묻기: 챗봇(/chat)으로 가는 입구. 질문을 쓰면 챗봇 화면이 바로 이어서 답한다.
// 챗봇은 로그인이 필요하다. 로그인하지 않았으면 로그인한 뒤 질문이 이어진다.
export default function AiSearch() {
  const router = useRouter();
  /** 오늘 남은 질문 수. 아직 모르거나 받지 못했으면 null */
  const [quota, setQuota] = useState<ChatQuota | "guest" | null>(null);

  useEffect(() => {
    let active = true;
    // 질문 수(/api/chat/quota)는 로그인해야 받을 수 있다. 로그인부터 확인해서, 비로그인이면 부르지 않는다(401·재발급이 생기지 않게, #267)
    checkLogin()
      .then((member): Promise<ChatQuota | "guest"> =>
        member ? getQuota({ redirectOnUnauthorized: false }) : Promise.resolve("guest"),
      )
      .then((data) => active && setQuota(data))
      .catch((error: unknown) => active && setQuota(error instanceof ApiError && error.status === 401 ? "guest" : null));
    return () => {
      active = false;
    };
  }, []);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const question = String(new FormData(event.currentTarget).get("question") ?? "").trim();
    if (question) {
      savePendingQuestion(question);
      router.push("/chat");
    }
  }

  return (
    <div className={styles.root}>
      <form className={styles.prompt} onSubmit={submit}>
        <Icon name="sparkle" size={22} className={styles.promptIcon} />
        <input
          type="text"
          name="question"
          aria-label="AI에게 물어볼 내용"
          placeholder="예: 고양이가 춤추는 그 밈 뭐더라?"
          maxLength={MAX_QUESTION_LENGTH}
          autoComplete="off"
          required
        />
        <button type="submit" className="btn btn-primary btn-icon btn-pill" aria-label="AI에게 묻기">
          <Icon name="arrow-right" size={18} strokeWidth={2} />
        </button>
      </form>
      <div className={styles.notice}>
        <p className={styles.quota}>
          <QuotaText quota={quota} />
        </p>
        <p>질문은 답변을 만들기 위해 Google Gemini로 전송되니 개인정보는 입력하지 마세요.</p>
      </div>
      {/* 로그인 전에도 보이는 로그인 필요 화면 링크라 미리 불러오지 않는다 */}
      <Link href="/chat" prefetch={false} className="section-more">
        지난 대화 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
      </Link>
    </div>
  );
}

function QuotaText({ quota }: { quota: ChatQuota | "guest" | null }) {
  if (quota === null) {
    return null;
  }
  if (quota === "guest") {
    return "로그인하면 질문할 수 있어요";
  }
  if (!quota.enabled) {
    return "지금은 AI를 쓸 수 없어요";
  }
  if (quota.remaining === 0) {
    return "오늘 질문을 모두 썼어요. 밤 12시에 다시 채워져요";
  }
  return (
    <>
      오늘 남은 질문 <b className="text-violet num">{quota.remaining}</b>
      <span className="num">/{quota.limit}</span>
    </>
  );
}
