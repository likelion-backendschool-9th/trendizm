// 챗봇 API. 백엔드 chat.application.dto와 같은 모양이다.
import { apiFetch, apiStream } from "@/lib/api/client";
import { ApiError, networkError, type ErrorResponse, type PageResponse } from "@/lib/api/types";

/** 답변의 근거 문서 */
export type ChatSource = {
  target: string;
  targetId: number;
  word: string;
  title: string | null;
  sourceUrl: string;
  /** 관리자가 경고한 단어 */
  warned: boolean;
};

export type ChatMessage = {
  id: number;
  role: "user" | "assistant";
  content: string;
  /** 등록된 문서를 근거로 답했는지. 질문은 항상 false */
  grounded: boolean;
  sources: ChatSource[];
};

/** enabled가 false면 AI가 꺼져 있어 남은 횟수가 있어도 질문할 수 없다 */
export type ChatQuota = { enabled: boolean; limit: number; remaining: number };

/** 답변을 끝까지 만들고 저장한 결과 */
export type ChatAnswerResult = {
  conversationId: number;
  title: string;
  questionId: number;
  answerId: number;
  grounded: boolean;
};

const CONVERSATIONS = "/api/chat/conversations";

type MessagePage = { messages: ChatMessage[]; hasMore: boolean };

/** 마지막에 쓴 대화와 최근 메시지. 나눈 대화가 없으면 null */
export async function getLatestConversation(signal?: AbortSignal): Promise<({ id: number } & MessagePage) | null> {
  const { content } = await apiFetch<PageResponse<{ id: number }>>(`${CONVERSATIONS}?page=0&size=1`, { signal });
  if (content.length === 0) {
    return null;
  }
  const { id } = content[0];
  try {
    return { id, ...(await apiFetch<MessagePage>(`${CONVERSATIONS}/${id}/messages`, { signal })) };
  } catch (error) {
    // 두 요청 사이에 다른 창에서 비웠다
    if (error instanceof ApiError && error.code === "CHAT_CONVERSATION_NOT_FOUND") {
      return null;
    }
    throw error;
  }
}

/** before 메시지보다 먼저 쓴 메시지 한 묶음 */
export function getMessages(conversationId: number, before: number) {
  return apiFetch<MessagePage>(`${CONVERSATIONS}/${conversationId}/messages?before=${before}`);
}

/** 내 대화를 모두 지운다 */
export function clearConversations() {
  return apiFetch(CONVERSATIONS, { method: "DELETE" });
}

/** 로그인하지 않아도 볼 수 있는 화면에서는 redirectOnUnauthorized: false로 부른다(401이면 ApiError만 던진다) */
export function getQuota(options?: { redirectOnUnauthorized: boolean }) {
  return apiFetch<ChatQuota>("/api/chat/quota", options);
}

/** 질문마다 새로 만드는 값(16진수 32자). 정지할 때 어느 질문인지 가리킨다. randomUUID는 https가 아니면 없어서 쓰지 않는다 */
export function newRequestId(): string {
  return Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

/** 정지를 기다리는 가장 긴 시간. 넘으면 실패로 본다 */
const CANCEL_TIMEOUT_MS = 3000;

/** 만들고 있는 답변을 저장하지 않게 정지한다. 이미 저장하기 시작해서 멈출 수 없으면 false */
export async function cancelAnswer(requestId: string): Promise<boolean> {
  const { canceled } = await apiFetch<{ canceled: boolean }>(`/api/chat/messages/${requestId}/cancel`, {
    method: "POST",
    redirectOnUnauthorized: false,
    signal: AbortSignal.timeout(CANCEL_TIMEOUT_MS),
  });
  return canceled;
}

type AskHandlers = {
  /** 서버가 질문을 받아 답변을 만들기 시작했다. 이때부터 질문 횟수가 쓰인다 */
  onStart: () => void;
  /** 답변에 쓴 근거 문서. 첫 글자보다 먼저 한 번 온다. 근거가 없으면 빈 목록 */
  onSources: (sources: ChatSource[]) => void;
  onDelta: (text: string) => void;
};

/**
 * 질문하고 답변을 오는 대로 넘긴다. 저장까지 끝나면 결과를 돌려준다.
 * 시작하지 못했거나 도중에 실패하면 ApiError, signal로 멈추면 AbortError를 던진다. 그때는 질문과 답변이
 * 저장되지 않는다. 단, cancelAnswer 없이 거의 끝날 때 끊기면 서버가 끝까지 만든 것으로 보고 저장할 수 있다
 */
export async function askQuestion(
  body: { conversationId?: number; question: string; requestId: string },
  { onStart, onSources, onDelta }: AskHandlers,
  signal: AbortSignal,
): Promise<ChatAnswerResult> {
  const response = await apiStream("/api/chat/messages", { method: "POST", body, signal });
  onStart();
  for await (const { event, data } of readEvents(response, signal)) {
    if (event === "sources") {
      onSources((data as { sources: ChatSource[] }).sources);
    } else if (event === "delta") {
      onDelta((data as { text: string }).text);
    } else if (event === "done") {
      return data as ChatAnswerResult;
    } else if (event === "error") {
      throw new ApiError(response.status, data as ErrorResponse);
    }
  }
  // done도 error도 없이 끝났다(서버가 꺼짐 등)
  throw networkError();
}

/** SSE 본문을 이벤트 단위로 읽는다. 이벤트는 빈 줄로 나뉘고, 조각은 이벤트나 글자 중간에서도 끊겨 온다 */
async function* readEvents(response: Response, signal: AbortSignal): AsyncGenerator<{ event: string; data: unknown }> {
  if (!response.body) {
    throw networkError();
  }
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) return;
      buffer += value;
      const blocks = buffer.split("\n\n");
      buffer = blocks.pop() ?? "";
      for (const block of blocks) {
        let event = "";
        let data = "";
        for (const line of block.split("\n")) {
          if (line.startsWith("event:")) event = line.slice("event:".length).trim();
          else if (line.startsWith("data:")) data += line.slice("data:".length);
        }
        if (event && data) {
          yield { event, data: JSON.parse(data) };
        }
      }
    }
  } catch (error) {
    // 읽는 도중 연결이 끊기면 브라우저마다 다른 오류가 난다. 우리가 멈춘 것이 아니면 네트워크 오류로 본다
    throw signal.aborted ? error : networkError();
  } finally {
    reader.cancel().catch(() => {});
  }
}
