// 챗봇 API. 백엔드 chat.application.dto와 같은 모양이다.
import { apiFetch, apiStream } from "@/lib/api/client";
import { ApiError, networkError, type ErrorResponse, type PageResponse } from "@/lib/api/types";

export type ChatConversation = {
  id: number;
  /** 첫 질문 앞 30글자 */
  title: string;
  /** 마지막 메시지 시각(한국 시간, 예: 2026-12-03T10:15:30) */
  lastMessageAt: string;
};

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

export type ChatQuota = { limit: number; remaining: number };

/** 답변을 끝까지 만들고 저장한 결과 */
export type ChatAnswerResult = {
  conversationId: number;
  title: string;
  questionId: number;
  answerId: number;
  grounded: boolean;
};

const CONVERSATIONS = "/api/chat/conversations";

export function getConversations(page: number, size: number) {
  return apiFetch<PageResponse<ChatConversation>>(`${CONVERSATIONS}?page=${page}&size=${size}`);
}

/** 최근 메시지부터 한 묶음. before를 넘기면 그 메시지보다 먼저 쓴 묶음이다 */
export function getMessages(conversationId: number, before?: number) {
  return apiFetch<{ title: string; messages: ChatMessage[]; hasMore: boolean }>(
    `${CONVERSATIONS}/${conversationId}/messages${before ? `?before=${before}` : ""}`,
  );
}

export function deleteConversation(conversationId: number) {
  return apiFetch(`${CONVERSATIONS}/${conversationId}`, { method: "DELETE" });
}

export function getQuota() {
  return apiFetch<ChatQuota>("/api/chat/quota");
}

type AskHandlers = {
  /** 답변에 쓴 근거 문서. 첫 글자보다 먼저 한 번 온다. 근거가 없으면 빈 목록 */
  onSources: (sources: ChatSource[]) => void;
  onDelta: (text: string) => void;
};

/**
 * 질문하고 답변을 오는 대로 넘긴다. 저장까지 끝나면 결과를 돌려준다.
 * 시작하지 못했거나 도중에 실패하면 ApiError, signal로 멈추면 AbortError를 던진다. 그때는 질문과 답변이
 * 저장되지 않는다. 단, 거의 끝날 때 멈추거나 끊기면 서버가 끝까지 만든 것으로 보고 저장할 수 있다
 */
export async function askQuestion(
  body: { conversationId?: number; question: string },
  { onSources, onDelta }: AskHandlers,
  signal: AbortSignal,
): Promise<ChatAnswerResult> {
  const response = await apiStream("/api/chat/messages", { method: "POST", body, signal });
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
