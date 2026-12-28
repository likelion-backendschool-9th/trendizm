import { networkError } from "./types";

/** 이벤트 하나. 내용이 빈 이벤트(data 줄만 있음)는 data가 null이다 */
export type SseEvent = { event: string; data: unknown };

/**
 * apiStream으로 받은 SSE 본문을 이벤트 단위로 읽는다. 이벤트는 빈 줄로 나뉘고, 조각은 이벤트나 글자 중간에서도 끊겨 온다.
 * 서버가 닫으면 끝나고, 읽는 도중 끊기면 ApiError(NETWORK_ERROR), signal로 멈추면 AbortError를 던진다.
 * onReceive는 조각이 올 때마다 부른다. 이벤트가 아닌 서버의 빈 신호(주석)도 알 수 있어, 연결이 살아 있는지 볼 때 쓴다
 */
export async function* readSseEvents(
  response: Response,
  signal: AbortSignal,
  onReceive?: () => void,
): AsyncGenerator<SseEvent> {
  if (!response.body) {
    throw networkError();
  }
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) return;
      onReceive?.();
      buffer += value;
      const blocks = buffer.split("\n\n");
      buffer = blocks.pop() ?? "";
      for (const block of blocks) {
        let event = "";
        let data: string | null = null;
        for (const line of block.split("\n")) {
          if (line.startsWith("event:")) event = line.slice("event:".length).trim();
          else if (line.startsWith("data:")) data = (data ?? "") + line.slice("data:".length);
        }
        if (event && data !== null) {
          yield { event, data: data ? JSON.parse(data) : null };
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
