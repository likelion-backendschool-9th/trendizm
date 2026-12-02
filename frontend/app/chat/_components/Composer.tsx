"use client";

import { useState, type FormEvent, type KeyboardEvent } from "react";
import styles from "@/app/chat/_components/ChatScreen.module.css";
import { MAX_QUESTION_LENGTH } from "@/app/chat/_lib/pendingQuestion";
import Icon from "@/components/Icon";

/** 이 글자 수부터 남은 길이를 보여 준다 */
const SHOW_COUNT_FROM = MAX_QUESTION_LENGTH - 100;

type ComposerProps = {
  answering: boolean;
  /** 질문할 수 없는 까닭. undefined면 질문할 수 있다(빈 글자면 막기만 하고 안내는 없다) */
  blockedReason?: string;
  /** 대화가 길어져 AI가 앞부분을 기억하지 못하는지 */
  remembersRecentOnly: boolean;
  onAsk: (question: string) => void;
  onStop: () => void;
};

/** 질문 입력창. Enter로 보내고 Shift+Enter로 줄을 바꾼다. 답변을 만드는 동안에는 보내기가 정지로 바뀐다 */
export default function Composer({ answering, blockedReason, remembersRecentOnly, onAsk, onStop }: ComposerProps) {
  const [draft, setDraft] = useState("");
  const blocked = blockedReason !== undefined;
  const canSend = !answering && !blocked && draft.trim() !== "";

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (canSend) {
      onAsk(draft.trim());
      setDraft("");
    }
  }

  function handleKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    // 한글을 조합하는 중의 Enter는 글자를 확정하는 것이라 보내지 않는다
    if (event.key === "Enter" && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      event.currentTarget.form?.requestSubmit();
    }
  }

  return (
    <form className={styles.composer} onSubmit={submit}>
      <div className={styles.composerIn}>
        {blockedReason && <p className="b-note">{blockedReason}</p>}
        <div className={styles.inputBox}>
          <textarea
            rows={1}
            value={draft}
            maxLength={MAX_QUESTION_LENGTH}
            placeholder="밈에 대해 무엇이든 물어보세요"
            aria-label="질문"
            aria-describedby="chat-notice"
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={handleKeyDown}
          />
          {draft.length >= SHOW_COUNT_FROM && (
            <span className={`num b-fs-meta ${styles.count}`}>
              {draft.length}/{MAX_QUESTION_LENGTH}
            </span>
          )}
          {/* key가 다르지 않으면 정지를 누르는 순간 같은 버튼이 보내기로 바뀌어 눌린 것으로 이어질 수 있다 */}
          {answering ? (
            <button key="stop" type="button" className="b-btn b-btn-sec" onClick={onStop}>
              정지
            </button>
          ) : (
            <button key="send" type="submit" className="b-btn b-btn-pri" disabled={!canSend}>
              <Icon name="send" size={16} /> 보내기
            </button>
          )}
        </div>
        <p id="chat-notice" className={styles.notice}>
          질문은 답변을 만들기 위해 Google Gemini로 전송돼요. 개인정보는 입력하지 마세요. 대화는 언제든 삭제할 수 있어요.
          {remembersRecentOnly && " AI는 이 대화의 최근 질문 3개까지만 기억해요."}
        </p>
      </div>
    </form>
  );
}
