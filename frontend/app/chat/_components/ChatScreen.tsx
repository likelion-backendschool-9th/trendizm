"use client";

import { useEffect, useEffectEvent, useLayoutEffect, useRef, useState } from "react";
import { AnswerMessage, QuestionMessage } from "@/app/chat/_components/ChatMessages";
import styles from "@/app/chat/_components/ChatScreen.module.css";
import Composer, { type Stopping } from "@/app/chat/_components/Composer";
import {
  askQuestion,
  cancelAnswer,
  type ChatAnswerResult,
  type ChatMessage,
  type ChatQuota,
  type ChatSource,
  clearConversations,
  getLatestConversation,
  getMessages,
  getQuota,
  newRequestId,
} from "@/app/chat/_lib/chatApi";
import { msUntilKoreanMidnight } from "@/app/chat/_lib/format";
import { savePendingQuestion, takePendingQuestion } from "@/app/chat/_lib/pendingQuestion";
import BModal from "@/components/BModal";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import { ApiError } from "@/lib/api/types";

// 챗봇 화면: 남은 질문 수와 대화 비우기, 메시지, 입력창.
// 대화는 회원마다 하나만 쓴다. 들어오면 이어서 열리고, 새로 시작하려면 대화를 비운다.
// 서버에는 대화를 여러 개 저장할 수 있어서, 마지막에 쓴 대화를 내 대화로 본다.
// 질문과 답변은 서버가 끝까지 만들었을 때만 저장한다. 그래서 저장된 메시지(messages)와 지금 묻는 차례(turn)를 따로 둔다.
// 멈췄거나 실패한 차례는 turn에 남아 있다가 다음 질문을 하면 사라진다.

/** 맨 아래에서 이만큼 안쪽을 보고 있으면 새 글이 올 때 따라 내려간다. 위로 올려 읽는 중이면 그대로 둔다 */
const STICK_DISTANCE = 80;

/** AI가 기억하는 이전 메시지 수. 백엔드 ChatAnswerServiceImpl.HISTORY_SIZE와 같다 */
const REMEMBERED_MESSAGES = 6;

/** 지금 묻는 차례 */
type Turn = {
  question: string;
  answer: string;
  /** 아직 안 왔으면 null */
  sources: ChatSource[] | null;
  status: "answering" | "stopped" | "failed";
  /** 멈췄거나 실패한 까닭 */
  notice?: string;
  retryable?: boolean;
};

export default function ChatScreen() {
  const [toast, showToast] = useBToast();
  /** 아직 나눈 대화가 없으면 null. 첫 답변이 저장되면 생긴다 */
  const [conversationId, setConversationId] = useState<number | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [hasOlder, setHasOlder] = useState(false);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [load, setLoad] = useState<"loading" | "ready" | "failed">("loading");
  /** "다시 불러오기"를 누른 횟수. 바뀌면 처음부터 다시 불러온다 */
  const [reloads, setReloads] = useState(0);
  const [turn, setTurn] = useState<Turn | null>(null);
  const [quota, setQuota] = useState<ChatQuota | null>(null);
  const [clearing, setClearing] = useState<{ busy: boolean; error?: string } | null>(null);

  const scrollRef = useRef<HTMLDivElement>(null);
  /** 맨 아래를 따라갈지 */
  const stickRef = useRef(true);
  /** 이전 메시지를 위에 붙이기 직전의 높이. 붙인 뒤 늘어난 만큼 내려서 보던 자리를 지킨다 */
  const heightBeforeOlderRef = useRef<number | null>(null);
  const controllerRef = useRef<AbortController | null>(null);
  const stoppedRef = useRef(false);
  /** 지금 질문의 requestId */
  const requestIdRef = useRef("");
  /** 정지를 누른 질문. 화면에 반영되기 전에 빠르게 다시 누르는 것도 막으려고 상태와 따로 둔다 */
  const stoppingRef = useRef<AbortController | null>(null);
  const [stopping, setStopping] = useState<Stopping>(null);
  /** 서버가 질문을 받아 답변을 만드는 중인지 */
  const startedRef = useRef(false);

  const answering = turn?.status === "answering";
  const disabled = quota?.enabled === false;
  const noQuota = quota?.remaining === 0;
  const blocked = disabled || noQuota;

  useEffect(() => {
    let active = true;
    getQuota()
      .then((data) => active && setQuota(data))
      .catch(() => {});
    getLatestConversation()
      .then((latest) => {
        if (active) {
          setConversationId(latest?.id ?? null);
          setMessages(latest?.messages ?? []);
          setHasOlder(latest?.hasMore ?? false);
          setLoad("ready");
        }
      })
      .catch(() => active && setLoad("failed"));
    return () => {
      active = false;
      // 화면을 나가면 만들던 답변을 끊는다
      controllerRef.current?.abort();
    };
  }, [reloads]);

  // 횟수를 다 쓴 채 열어 둔 화면은 한국 시간 자정에 횟수가 채워지면 다시 질문할 수 있게 한다.
  // 절전이나 숨은 탭에서는 타이머가 늦을 수 있어, 탭으로 돌아왔을 때도 확인한다. 꺼져 있던 AI가 켜진 것도 이때 안다
  useEffect(() => {
    if (!blocked) return;
    let active = true;
    const refresh = () => {
      if (document.visibilityState === "hidden") return;
      getQuota()
        .then((data) => active && setQuota(data))
        .catch(() => {});
    };
    // 이 컴퓨터의 시계가 조금 빨라도 서버의 날짜가 바뀐 뒤에 묻도록 몇 초 늦춘다
    const timer = setTimeout(refresh, msUntilKoreanMidnight() + 5000);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      active = false;
      clearTimeout(timer);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, [blocked]);

  // 답변을 만드는 중에 탭을 닫거나 새로 고치면 답변은 사라지고 질문 횟수만 쓰이므로 한 번 묻는다(문구는 브라우저가 정한다).
  // 서버가 질문을 받기 전에는 묻지 않는다. 로그인이 풀려 로그인 화면으로 보낼 때 막지 않게 하려는 것이다
  useEffect(() => {
    if (!answering) return;
    const confirmLeave = (event: BeforeUnloadEvent) => {
      if (startedRef.current) {
        event.preventDefault();
      }
    };
    window.addEventListener("beforeunload", confirmLeave);
    return () => window.removeEventListener("beforeunload", confirmLeave);
  }, [answering]);

  const askPending = useEffectEvent(() => {
    const question = takePendingQuestion();
    if (question) {
      void ask(question);
    }
  });

  // 메인·밈 검색에서 쓴 질문이나 로그인 때문에 보내지 못한 질문을 이어서 보낸다.
  // 바로 하지 않고 미루는 까닭: 개발 모드는 effect를 두 번 돌리는데, 첫 번째에서 꺼내면 질문이 바로 끊기고 사라진다
  useEffect(() => {
    if (load !== "ready") return;
    const timer = setTimeout(askPending, 0);
    return () => clearTimeout(timer);
  }, [load]);

  useLayoutEffect(() => {
    const box = scrollRef.current;
    if (!box) return;
    if (heightBeforeOlderRef.current !== null) {
      box.scrollTop += box.scrollHeight - heightBeforeOlderRef.current;
      heightBeforeOlderRef.current = null;
    } else if (stickRef.current) {
      box.scrollTop = box.scrollHeight;
    }
  }, [messages, turn, load]);

  // 입력창이 늘거나 안내가 떠서 메시지 칸이 줄어도 맨 아래 글이 가려지지 않게 한다
  useEffect(() => {
    const box = scrollRef.current;
    if (!box) return;
    const observer = new ResizeObserver(() => {
      if (stickRef.current) {
        box.scrollTop = box.scrollHeight;
      }
    });
    observer.observe(box);
    return () => observer.disconnect();
  }, []);

  async function loadOlder() {
    if (conversationId === null || loadingOlder) return;
    setLoadingOlder(true);
    try {
      const page = await getMessages(conversationId, messages[0].id);
      heightBeforeOlderRef.current = scrollRef.current?.scrollHeight ?? null;
      setMessages((previous) => [...page.messages, ...previous]);
      setHasOlder(page.hasMore);
    } catch {
      // 버튼이 그대로 남아 다시 누를 수 있다
    }
    setLoadingOlder(false);
  }

  async function ask(question: string) {
    if (controllerRef.current) return;
    const controller = new AbortController();
    controllerRef.current = controller;
    const requestId = newRequestId();
    requestIdRef.current = requestId;
    stickRef.current = true;
    let answer = "";
    let sources: ChatSource[] = [];
    setTurn({ question, answer, sources: null, status: "answering" });
    try {
      let id = conversationId;
      if (id === null) {
        // 다른 창에서 먼저 대화를 시작했으면 거기에 잇는다. 확인하지 않으면 대화가 둘로 나뉘어 하나가 보이지 않게 된다
        const latest = await getLatestConversation(controller.signal);
        if (latest) {
          id = latest.id;
          setConversationId(latest.id);
          setMessages(latest.messages);
          setHasOlder(latest.hasMore);
        }
      }
      const result = await askWhenReady(
        { conversationId: id ?? undefined, question, requestId },
        {
          onStart: () => {
            startedRef.current = true;
          },
          onSources: (found) => {
            sources = found;
            setTurn((previous) => previous && { ...previous, sources: found });
          },
          onDelta: (text) => {
            answer += text;
            const soFar = answer;
            setTurn((previous) => previous && { ...previous, answer: soFar });
          },
        },
        controller.signal,
        stoppedRef.current,
      );
      setConversationId(result.conversationId);
      setMessages((previous) => [
        ...previous,
        { id: result.questionId, role: "user", content: question, grounded: false, sources: [] },
        { id: result.answerId, role: "assistant", content: answer, grounded: result.grounded, sources },
      ]);
      setTurn(null);
      stoppedRef.current = false;
    } catch (error) {
      // 정지했으면 저장되지 않는다. 정지를 서버에 알리지 못했을 때만 거의 끝난 답변이 저장될 수 있다
      const stopped =
        controller.signal.aborted || (error instanceof ApiError && error.code === "CHAT_ANSWER_CANCELED");
      const failure = stopped
        ? { status: "stopped" as const, notice: "답변을 멈췄어요.", retryable: true }
        : { status: "failed" as const, ...describe(error) };
      if (error instanceof ApiError && error.status === 401) {
        // apiFetch가 로그인 화면으로 보내는 중이다. 로그인하고 돌아오면 이어서 묻는다
        savePendingQuestion(question);
      }
      if (error instanceof ApiError && error.code === "CHAT_CONVERSATION_NOT_FOUND") {
        // 다른 창에서 대화를 비웠다. 이 화면도 비우고, 다시 질문하면 처음부터 시작한다
        reset();
      }
      setTurn((previous) => previous && { ...previous, ...failure });
    } finally {
      controllerRef.current = null;
      startedRef.current = false;
      setStopping(null);
    }
    // 남은 횟수를 못 받아도 질문은 할 수 있다. 실제 제한은 서버가 한다
    getQuota()
      .then(setQuota)
      .catch(() => {});
  }

  /**
   * 서버에 정지를 알리고 받던 답변을 끊는다. 이미 저장하기 시작한 답변이면 끊지 않는다. 곧 끝까지 와서 저장된 답변으로 보인다
   * (끊으면 "다시 질문하기"로 같은 질문과 답변이 두 번 남을 수 있다). 그래서 결과를 기다리는 동안과 멈출 수 없을 때는 다시 눌러도 무시한다.
   * 서버에 알리지 못하면 바로 끊는다
   */
  async function stop() {
    const controller = controllerRef.current;
    if (!controller || stoppingRef.current === controller) return;
    stoppingRef.current = controller;
    stoppedRef.current = true;
    setStopping("canceling");
    const canceled = await cancelAnswer(requestIdRef.current).catch(() => true);
    if (canceled) {
      controller.abort();
    } else if (controllerRef.current === controller) {
      setStopping("finishing");
    }
  }

  function reset() {
    setConversationId(null);
    setMessages([]);
    setHasOlder(false);
  }

  async function confirmClear() {
    setClearing({ busy: true });
    try {
      await clearConversations();
    } catch {
      setClearing({ busy: false, error: "대화를 비우지 못했어요. 잠시 뒤 다시 시도해 주세요." });
      return;
    }
    reset();
    setTurn(null);
    setClearing(null);
    showToast("대화를 비웠어요");
  }

  const empty = load === "ready" && messages.length === 0 && !turn;

  return (
    <section className={styles.chat} aria-label="대화">
      <header className={styles.head}>
        {quota && !disabled && (
          <span className={`b-tag ${noQuota ? "b-tag-k" : "b-tag-m"}`}>
            오늘 남은 질문{" "}
            <span className="num">
              {quota.remaining}/{quota.limit}
            </span>
          </span>
        )}
        {conversationId !== null && (
          <button
            type="button"
            className={`b-btn b-btn-ghost b-btn-sm ${styles.clear}`}
            disabled={answering}
            onClick={() => setClearing({ busy: false })}
          >
            <Icon name="trash" size={16} /> 대화 비우기
          </button>
        )}
      </header>

      <div
        ref={scrollRef}
        className={styles.messages}
        // 글만 있는 칸이라 키보드로도 내릴 수 있게 초점을 받는다
        tabIndex={0}
        role="log"
        aria-label="메시지"
        aria-busy={answering}
        onScroll={(event) => {
          const box = event.currentTarget;
          stickRef.current = box.scrollHeight - box.scrollTop - box.clientHeight < STICK_DISTANCE;
        }}
      >
        <div className={styles.messagesIn}>
          {load === "loading" && (
            <div className="b-loading" role="status" aria-label="대화를 불러오는 중">
              <i />
              <i />
              <i />
            </div>
          )}
          {load === "failed" && (
            <div className="b-empty" role="alert">
              <b>대화를 불러오지 못했어요</b>
              <button
                type="button"
                className="b-btn b-btn-sec"
                onClick={() => {
                  setLoad("loading");
                  setReloads((count) => count + 1);
                }}
              >
                다시 불러오기
              </button>
            </div>
          )}
          {empty && (
            <div className="b-empty">
              <span className="b-empty-em">
                <Icon name="comment" size={22} />
              </span>
              <b>궁금한 밈이나 유행어를 물어보세요</b>
              <p>등록된 밈 문서를 찾아 뜻과 출처를 알려 드려요</p>
            </div>
          )}

          {hasOlder && (
            <button
              type="button"
              className={`b-btn b-btn-ghost b-btn-sm ${styles.older}`}
              disabled={loadingOlder}
              onClick={loadOlder}
            >
              {loadingOlder ? "불러오는 중" : "이전 메시지 보기"}
            </button>
          )}
          {messages.map((message) =>
            message.role === "user" ? (
              <QuestionMessage key={message.id} content={message.content} />
            ) : (
              <AnswerMessage
                key={message.id}
                content={message.content}
                sources={message.sources}
                ungrounded={!message.grounded}
              />
            ),
          )}
          {turn && (
            <>
              <QuestionMessage content={turn.question} />
              {(answering || turn.answer) && (
                <AnswerMessage
                  content={turn.answer}
                  sources={turn.sources ?? []}
                  ungrounded={turn.sources?.length === 0}
                  typing={answering}
                />
              )}
              {turn.notice && (
                <div className={`b-note ${turn.status === "failed" ? "b-note-err" : ""} ${styles.turnNote}`} role="alert">
                  <p>{turn.notice}</p>
                  {turn.retryable && !blocked && (
                    <button type="button" className="b-btn b-btn-sec b-btn-sm" onClick={() => ask(turn.question)}>
                      다시 질문하기
                    </button>
                  )}
                </div>
              )}
            </>
          )}
        </div>
      </div>

      <Composer
        answering={answering}
        stopping={stopping}
        blockedReason={
          disabled
            ? "지금은 AI를 쓸 수 없어요. 지난 대화는 볼 수 있어요."
            : noQuota
              ? "오늘 질문할 수 있는 횟수를 모두 썼어요. 밤 12시에 다시 채워져요."
              : load !== "ready"
                ? ""
                : undefined
        }
        remembersRecentOnly={messages.length >= REMEMBERED_MESSAGES}
        onAsk={ask}
        onStop={stop}
      />

      <BModal
        open={clearing !== null}
        onClose={() => setClearing(null)}
        title="대화를 비울까요?"
        actions={
          <>
            <button type="button" className="b-btn b-btn-sec" onClick={() => setClearing(null)}>
              취소
            </button>
            <button type="button" className="b-btn b-btn-danger" disabled={clearing?.busy} onClick={confirmClear}>
              비우기
            </button>
          </>
        }
      >
        <p className="b-sub">지금까지의 질문과 답변이 모두 지워지고 되돌릴 수 없어요.</p>
        {clearing?.error && (
          <p className="b-err" role="alert">
            {clearing.error}
          </p>
        )}
      </BModal>
      {toast}
    </section>
  );
}

/** 멈춘 답변을 서버가 정리하는 동안 다시 보내 보는 횟수와 간격 */
const READY_RETRIES = 5;
const READY_RETRY_MS = 1000;

/**
 * 방금 답변을 멈췄다면 서버가 그 답변을 정리하기 전까지 새 질문을 막는다(CHAT_ANSWER_IN_PROGRESS).
 * 정리는 곧 끝나므로 오류로 보이지 않고 잠깐씩 기다렸다 다시 보낸다
 */
async function askWhenReady(
  body: Parameters<typeof askQuestion>[0],
  handlers: Parameters<typeof askQuestion>[1],
  signal: AbortSignal,
  justStopped: boolean,
): Promise<ChatAnswerResult> {
  for (let retry = 0; ; retry++) {
    try {
      return await askQuestion(body, handlers, signal);
    } catch (error) {
      const inProgress = error instanceof ApiError && error.code === "CHAT_ANSWER_IN_PROGRESS";
      if (!inProgress || !justStopped || retry === READY_RETRIES) {
        throw error;
      }
      await new Promise((resolve) => setTimeout(resolve, READY_RETRY_MS));
    }
  }
}

/** 실패를 화면 문구로. 다시 물어도 같은 결과인 실패는 다시 질문하기 버튼을 두지 않는다 */
function describe(error: unknown): { notice: string; retryable: boolean } {
  const code = error instanceof ApiError ? error.code : "";
  switch (code) {
    case "CHAT_ANSWER_IN_PROGRESS":
      return { notice: "아직 다른 답변을 만들고 있어요. 끝난 뒤 다시 질문해 주세요.", retryable: true };
    case "CHAT_DAILY_LIMIT_EXCEEDED":
      return { notice: "오늘 질문할 수 있는 횟수를 모두 썼어요.", retryable: false };
    case "CHAT_SERVICE_LIMIT_EXCEEDED":
      // 서버 전체 하루 AI 호출 수(Gemini 한도)를 다 씀. 태평양 시간 자정에 다시 채워져 시각은 적지 않는다
      return { notice: "오늘 받을 수 있는 AI 질문이 모두 찼어요. 나중에 다시 질문해 주세요.", retryable: false };
    case "CHAT_DISABLED":
      return { notice: "지금은 AI를 쓸 수 없어요.", retryable: false };
    case "CHAT_BUSY":
    case "CHAT_RATE_LIMITED":
      return { notice: "질문이 몰리고 있어요. 잠시 뒤 다시 질문해 주세요.", retryable: true };
    case "CHAT_ANSWER_BLOCKED":
      return { notice: "이 질문에는 답할 수 없어요.", retryable: false };
    case "CHAT_CONVERSATION_NOT_FOUND":
      return { notice: "다른 창에서 대화를 비웠어요. 다시 질문하면 처음부터 시작해요.", retryable: true };
    case "NETWORK_ERROR":
      return { notice: "연결이 끊겨 답변을 받지 못했어요.", retryable: true };
    case "INVALID_INPUT":
      return {
        notice: (error as ApiError).fieldMessage("question") ?? "질문을 다시 확인해 주세요.",
        retryable: false,
      };
    default:
      return { notice: "답변을 만들지 못했어요. 잠시 뒤 다시 질문해 주세요.", retryable: true };
  }
}
